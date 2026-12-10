package expression.builder.view;

import expression.builder.controller.ExpressionController;
import expression.builder.model.ExpressionEntry;
import expression.builder.model.VariableTypeLabels;
import expression.builder.util.ExpressionFormatter;
import usace.hec.expressions.DisplayNode;
import usace.hec.expressions.ExpressionNode;

import javax.swing.*;
import java.awt.*;
import java.util.function.Supplier;

/**
 * The Variable form (name, type, comments, Input definition) over the Expression Editor, Script Format and
 * Evaluation line. The explorer shows one for editing table rows, and the Add Variable dialog shows another.
 */
public class VariableEditorPanel extends JPanel {
    private static final String STRING_EMPTY = "";
    private static final Color NEUTRAL = new Color(0x2C, 0x5F, 0x8A);
    private static final Color GOOD = new Color(0x4C, 0xAF, 0x50);
    private static final Color BAD = new Color(0xD3, 0x2F, 0x2F);
    private static final double EDITOR_SHARE = 0.6;

    private final ExpressionController expressionController;
    private final Supplier<ExplorerListener> host;
    private final AddVariablePanel formPanel = new AddVariablePanel();
    private final ExpressionNodeTextBox textBox = new ExpressionNodeTextBox();
    private final JLabel evaluationLabel = createEvaluationLabel();
    private final JTextArea scriptTextArea = createScriptText();
    private final JScrollPane scriptScrollPane = new JScrollPane(scriptTextArea);
    private final JSplitPane expressionPreviewAndScript;
    private ExpressionNode currentExpression;

    //Input Variable bookkeeping for entry this edit started from, and whether Define... replaced it.
    private boolean wasEditingUpdatable = false;
    private String oldName = STRING_EMPTY;
    private boolean importChanged = false;
    private boolean freshImport = false;

    private String cleanPreviewText = STRING_EMPTY;
    private AddVariablePanel.Result cleanForm;
    //Names another row whose Input definition isn't saved yet, or null. The host holds one such definition at a time.
    private Supplier<String> otherUnsavedInput = () -> null;

    /** A row's unsaved edits, kept while another row is loaded. */
    public record Draft(AddVariablePanel.Result form, String expressionText, boolean wasEditingUpdatable, String oldName,
                        boolean importChanged, boolean freshImport) {
    }

    public VariableEditorPanel(ExpressionController expressionController, Supplier<ExplorerListener> host) {
        super(new BorderLayout());
        this.expressionController = expressionController;
        this.host = host;

        textBox.setTextUpdateListener(this::handleTextUpdate);
        //room to start typing: the Expression Editor gets the larger share of the split
        textBox.setPreferredSize(new Dimension(500, 150));
        textBox.setMinimumSize(new Dimension(100, 80));
        scriptScrollPane.setPreferredSize(new Dimension(500, 100));
        scriptScrollPane.setMinimumSize(new Dimension(100, 50));
        expressionPreviewAndScript = new JSplitPane(JSplitPane.VERTICAL_SPLIT, textBox, scriptScrollPane);
        expressionPreviewAndScript.setResizeWeight(EDITOR_SHARE);
        add(formPanel, BorderLayout.NORTH);
        add(expressionPreviewAndScript, BorderLayout.CENTER);
        add(evaluationLabel, BorderLayout.SOUTH);

        formPanel.setListener(new AddVariablePanelListener() {
            @Override
            public ExplorerListener.InputDefinition importRequested() {
                ExplorerListener listener = host.get();
                if (listener == null) {
                    return null;
                }
                String other = otherUnsavedInput.get();
                if (other != null) {
                    showProblem("Save first: the Input Variable \"" + other + "\" has a definition that isn't saved yet.");
                    return null;
                }
                ExplorerListener.InputDefinition definition = listener.defineInput(wasEditingUpdatable ? oldName : null);
                if (definition == null || definition.description() == null || definition.description().isBlank()) {
                    //cancelled: the row keeps its current definition
                    return null;
                }
                if (wasEditingUpdatable) {
                    //Redefining replaces the host variable this row was tracking. Only an actual save should
                    //change the host's map; releasing here would invalidate the still-valid original entry
                    //if this edit is abandoned before saving.
                    importChanged = true;
                }
                freshImport = true;
                //replace any earlier "Click Define..." message
                showDefaultValueEvaluation(formPanel.getResult().defaultValue());
                return definition;
            }

            @Override
            public void discardImport() {
                discardUnsavedImport();
            }

            @Override
            public void hideScript(boolean showScript) {
                //AddVariablePanel passes true for the expression types, which show Script Format
                scriptScrollPane.setVisible(showScript);
                expressionPreviewAndScript.revalidate();
                SwingUtilities.invokeLater(VariableEditorPanel.this::resetSplit);
            }

            @Override
            public void showEditor(boolean visible) {
                expressionPreviewAndScript.setVisible(visible);
                expressionPreviewAndScript.revalidate();
                if (visible) {
                    updateEvaluationLabel();
                }
            }

            @Override
            public void defaultValueChanged(String text) {
                showDefaultValueEvaluation(text);
            }

            @Override
            public void constantBorder() {
                textBox.setBorder("Constant Value");
            }

            @Override
            public void expressionBorder() {
                textBox.setBorder("Expression Editor");
            }
        });
        markClean();
    }

    //Gives the Expression Editor its share of the split over Script Format.
    public void resetSplit() {
        if (expressionPreviewAndScript.getHeight() > 0) {
            expressionPreviewAndScript.setDividerLocation(EDITOR_SHARE);
        } else {
            expressionPreviewAndScript.resetToPreferredSizes();
        }
    }

    public void setTitle(String title) {
        formPanel.setBorder(BorderFactory.createTitledBorder(title));
    }

    void setOtherUnsavedInput(Supplier<String> otherUnsavedInput) {
        this.otherUnsavedInput = otherUnsavedInput;
    }

    //Loads a table row into the form and editor. An unsaved Input definition here is left with the host (see discardUnsavedImport).
    public void load(ExpressionEntry e) {
        freshImport = false;
        boolean input = e.variableType().equals(AddVariablePanel.INPUT_TYPE);
        wasEditingUpdatable = input;
        oldName = input ? e.name() : STRING_EMPTY;
        importChanged = false;
        String definition = e.expression();
        ExplorerListener listener = host.get();
        if (input && listener != null) {
            //the host can describe the current definition (e.g. after an element was renamed); fall back to the stored text
            String current = listener.describeInput(e.name());
            if (current != null && !current.isBlank()) {
                definition = current;
            }
        }
        AddVariablePanel.Result prefill = new AddVariablePanel.Result(e.name(), e.comment(), e.variableType(), definition,
                input ? defaultValueText(e.defaultValue()) : STRING_EMPTY);
        formPanel.setPrefill(prefill);
        freshImport = false;
        textBox.setText(input ? STRING_EMPTY : e.expression());
        if (input) {
            showDefaultValueEvaluation(prefill.defaultValue());
        }
        markClean();
    }

    //This panel's unsaved edits, to restore later with restore().
    public Draft toDraft() {
        return new Draft(formPanel.getResult(), textBox.getExpression(), wasEditingUpdatable, oldName, importChanged, freshImport);
    }

    //Loads the row, then puts back the unsaved edits made to it. Saving compares against the row as it is stored.
    public void restore(ExpressionEntry e, Draft draft) {
        load(e);
        formPanel.setPrefill(draft.form());
        textBox.setText(draft.expressionText());
        wasEditingUpdatable = draft.wasEditingUpdatable();
        oldName = draft.oldName();
        importChanged = draft.importChanged();
        freshImport = draft.freshImport();
        if (isInput()) {
            showDefaultValueEvaluation(draft.form().defaultValue());
        }
    }

    public void clear() {
        freshImport = false;
        wasEditingUpdatable = false;
        oldName = STRING_EMPTY;
        importChanged = false;
        formPanel.reset();
        freshImport = false;
        textBox.setText(STRING_EMPTY);
        markClean();
    }

    //Tells the host to drop an Input definition chosen here that was never saved.
    public void discardUnsavedImport() {
        ExplorerListener listener = host.get();
        if (freshImport && listener != null) {
            listener.discardImport();
        }
        freshImport = false;
    }

    void markImportSaved() {
        freshImport = false;
    }

    public void markClean() {
        cleanPreviewText = textBox.getExpression();
        cleanForm = formPanel.getResult();
    }

    public boolean hasUnsavedEdits() {
        return !textBox.getExpression().equals(cleanPreviewText) || !formPanel.getResult().equals(cleanForm);
    }

    public AddVariablePanel.Result getForm() {
        return formPanel.getResult();
    }

    public void setDefineEnabled(boolean enabled) {
        formPanel.setDefineEnabled(enabled);
    }

    public boolean isInput() {
        return formPanel.getResult().variableType().equals(AddVariablePanel.INPUT_TYPE);
    }

    public boolean wasEditingUpdatable() {
        return wasEditingUpdatable;
    }

    public String oldName() {
        return oldName;
    }

    public boolean importChanged() {
        return importChanged;
    }

    public boolean hasFreshImport() {
        return freshImport;
    }

    public void focusName() {
        formPanel.focusName();
    }

    public int getCaretPosition() {
        return textBox.getCaretPosition();
    }

    public void setCaretPosition(int position) {
        textBox.setCaretPosition(position);
    }

    //Inserts [name] at the cursor; Input Variables have no expression, so they get a message instead.
    public void insertVariable(ExpressionEntry variable) {
        if (isInput()) {
            showProblem("Input Variables have no expression. Pick an expression row, or change the Variable Type, to use ["
                    + variable.name() + "].");
            return;
        }
        textBox.insertVariableAtCursor(variable);
    }

    public void insertNode(DisplayNode descriptor) {
        try {
            textBox.insertNodeAtCursor(descriptor);
        } catch (Exception e) {
            // Fallback: insert the default syntax string directly.
            // This keeps the UI resilient even when constructor reflection fails.
            try {
                String fallbackSyntax = descriptor.defaultSyntax(false);
                if (fallbackSyntax != null && !fallbackSyntax.isEmpty()) {
                    textBox.insertTextAtCursor(fallbackSyntax);
                    return;
                }
            } catch (Exception ex) { /* ignore */ }
            handleError(e, "Insert Error");
        }
    }

    public void setInfixSyntax(boolean infix) {
        textBox.setInfixSyntax(infix);
        if (currentExpression != null) {
            textBox.setExpressionNodeText(currentExpression);
        }
    }

    //Builds the row described by this panel. Returns null, after saying why in the evaluation line, if it isn't valid yet.
    public EditEvent buildEditEvent() throws Exception {
        AddVariablePanel.Result form = formPanel.getResult();
        boolean updatable = form.variableType().equals(AddVariablePanel.INPUT_TYPE);
        String expression = updatable ? form.expression() : textBox.getExpression();

        if (form.name().isBlank()) {
            showProblem("Enter a name for the variable.");
            return null;
        }
        if (updatable && form.expression().isBlank()) {
            showProblem("Click Define... to choose where this " + VariableTypeLabels.display(form.variableType()) + " gets its value.");
            return null;
        }
        if (!updatable && textBox.getExpression().isBlank()) {
            showProblem("Enter an expression in the Expression Editor.");
            return null;
        }
        if (!updatable && currentExpression == null) {
            String reason;
            try {
                expressionController.parseExpression(textBox.getExpression());
                reason = "it could not be evaluated";
            } catch (Exception parseError) {
                reason = describe(parseError);
            }
            showProblem("Fix the expression first: " + reason);
            return null;
        }
        EditEvent ev = expressionController.createEditEvent(this, form.name(), expression, form.comment(), form.variableType(),
                updatable ? form.defaultValue().trim() : textBox.getExpression());
        if (ev == null) {
            showProblem(updatable ? "The default value could not be parsed." : "The expression could not be parsed.");
        }
        return ev;
    }

    public void showProblem(String message) {
        evaluationLabel.setText(message);
        evaluationLabel.setForeground(BAD);
    }

    static String describe(Exception e) {
        Throwable t = e.getCause() != null ? e.getCause() : e;
        return t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
    }

    //Shows a stored default value as text that parses back to the same value (strings need quotes).
    private static String defaultValueText(Object value) {
        if (value == null) {
            return STRING_EMPTY;
        }
        return value instanceof String s ? "\"" + s + "\"" : String.valueOf(value);
    }

    //Evaluation line for an Input Variable's Default Value field.
    private void showDefaultValueEvaluation(String text) {
        if (text == null || text.isBlank()) {
            evaluationLabel.setText("Evaluation: N/A");
            evaluationLabel.setForeground(NEUTRAL);
            return;
        }
        try {
            Object value = expressionController.evaluateSafely(expressionController.parseExpression(text.trim()));
            evaluationLabel.setText("Evaluation: " + value);
            evaluationLabel.setForeground(GOOD);
        } catch (Exception e) {
            showProblem("Default Value: " + describe(e));
        }
    }

    //called for every update in the Expression Editor
    private void handleTextUpdate(String text) {
        try {
            if (!text.isEmpty()) {
                currentExpression = expressionController.parseExpression(text);
            } else {
                currentExpression = null;
            }
            updateEvaluationLabel();
            updateScriptTextArea(text);
        } catch (Exception e) {
            handleError(e, "Parse Error");
        }
    }

    private void updateEvaluationLabel() {
        if (currentExpression == null) {
            evaluationLabel.setText("Evaluation: N/A");
            evaluationLabel.setForeground(NEUTRAL);
            return;
        }
        try {
            Object result = expressionController.evaluateSafely(currentExpression);
            evaluationLabel.setText("Evaluation: " + (result != null ? result : "null"));
            evaluationLabel.setForeground(GOOD);
        } catch (Exception e) {
            handleError(e, "Evaluation Error");
        }
    }

    private void updateScriptTextArea(String text) {
        if (currentExpression == null) {
            scriptTextArea.setText("N/A");
        } else {
            scriptTextArea.setText(ExpressionFormatter.scriptPrint(text));
        }
    }

    private void handleError(Exception e, String context) {
        String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
        if (e.getCause() != null) {
            Throwable cause = e.getCause();
            msg = cause.getMessage() != null ? cause.getMessage() : cause.getClass().getSimpleName();
        }
        evaluationLabel.setText("Evaluation: " + context + " (" + msg + ")");
        evaluationLabel.setForeground(BAD);
        currentExpression = null;
    }

    private static JLabel createEvaluationLabel() {
        JLabel label = new JLabel("Evaluation: N/A");
        label.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
        label.setFont(new Font("SansSerif", Font.BOLD, 14));
        label.setForeground(NEUTRAL);
        label.setBackground(new Color(0xF5, 0xF5, 0xF5));
        label.setOpaque(true);
        return label;
    }

    private static JTextArea createScriptText() {
        JTextArea text = new JTextArea();
        text.setEditable(false);
        text.setFont(new Font("Monospaced", Font.PLAIN, 14));
        text.setBackground(new Color(245, 245, 245));
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setBorder(BorderFactory.createTitledBorder("Script Format"));
        return text;
    }
}
