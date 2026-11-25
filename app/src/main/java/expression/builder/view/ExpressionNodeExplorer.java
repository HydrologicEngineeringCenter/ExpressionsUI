package expression.builder.view;

import expression.builder.controller.ExpressionController;
import expression.builder.model.ExpressionNodeRegistry;
import expression.builder.model.VariableTypeLabels;
import usace.hec.expressions.*;

import javax.swing.*;
import javax.swing.border.EmptyBorder;

import expression.builder.model.ExpressionEntry;
import expression.builder.util.ExpressionFormatter;


import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.List;

public class ExpressionNodeExplorer extends JPanel{
    private final static String STRING_EMPTY = "";
    private ExpressionNode currentExpression;
    private ExpressionNodeTextBox textBox;
    private JLabel evaluationLabel;
    private JTextArea scriptTextArea;
    private JScrollPane scriptScrollPane;
    private JTextArea commentTextArea;
    private JTextArea expresssionTextArea;
    private JTextArea operationDescriptionArea;
    private JButton saveButton;
    private VariableTableView variableView;
    private ExpressionController expressionController;
    private JFrame frame;
    private JMenuBar menuBar;
    private AddVariablePanel formPanel = new AddVariablePanel();

    //NOT IMPLEMENTED IN LIBRARY, software that uses this library must implement an Explorer listener

    private ExplorerListener listener = new ExplorerListener() {
        //DUMMY EXPLORER LISTENER, DOES NOTHING
        @Override
        public String importUpdatable() {
            return "...";
        }

        @Override
        public void confirmUpdatableSaved(String name) {
        }

        @Override
        public void discardImport() {

        }

        @Override
        public void replace(String oldName, String name) {

        }

        @Override
        public void releaseUpdatable(String name) {

        }

        @Override
        public void changesMade() {
            
        }
    };

    //Resolve lost dependency from import if an Updatable needs to be edited
    private boolean wasEditingUpdatable = false;
    private String oldName;
    //Set when re-importing replaces the confirmed variable the current edit started from. Release of
    //the old host entry is controlled during saving (see saveRow), so an edit abandoned after a re-import won't mark
    // the original entry as released.
    private boolean importChanged = false;
    
    //Set when the editMenu popup requests an edit; carried through to prefill the next Add/Edit Variable dialog.
    private AddVariablePanel.Result pendingEdit;
    private JSplitPane expressionPreviewAndScript;

    private String cleanPreviewText = "";
    private AddVariablePanel.Result cleanForm;
    private String loadedName;
    private boolean freshImport = false;


    public ExpressionNodeExplorer() {
        initUI();
    }

    //Standalone launcher — demonstrates hosting this panel in its own top-level window. An embedding
    //app should instead construct ExpressionNodeExplorer directly and own the window lifecycle itself,
    //calling confirmSaveOnClose()/save() from its own close handling (this panel never calls System.exit).
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); }
            catch (Exception e) { e.printStackTrace(); }
            ExpressionNodeExplorer explorer = new ExpressionNodeExplorer();

            JFrame frame = new JFrame("HEC Expression Builder");
            //DO_NOTHING_ON_CLOSE so the close-confirmation dialog below can stop the close (Cancel); the
            //Yes/No branches drive the actual dispose/exit themselves once the save decision has been made.
            frame.setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
            frame.setJMenuBar(explorer.getMenuBar());
            frame.setContentPane(explorer);
            frame.setSize(1100, 700);
            frame.setLocationRelativeTo(null);
            frame.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosing(WindowEvent e) {
                    if (explorer.confirmSaveOnClose()) {
                        frame.dispose();
                        System.exit(0);
                    }
                }
            });
            frame.setVisible(true);
        });
    }

    private void initUI() {
        List<DisplayNode> nodes = ExpressionNodeRegistry.getAllNodes();

        menuBar = new JMenuBar();
        JMenu fileMenu = new JMenu("File");
        JMenuItem saveItem = new JMenuItem("Save");
        saveItem.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_S, Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx()));
        saveItem.addActionListener(e -> save());
        fileMenu.add(saveItem);
        menuBar.add(fileMenu);

        variableView = new VariableTableView();
        variableView.setMinimumSize(new Dimension(150, 100));

        expressionController = new ExpressionController();

        try {
            expressionController.load();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Failed to load saved variables: " + ex.getMessage(), "Load Error", JOptionPane.ERROR_MESSAGE);
        }

        variableView.setData(expressionController.getExpressions());
        variableView.setInvalidRows(expressionController.revalidateRows());

        commentTextArea = createGenericText("Comment");
        expresssionTextArea = createGenericText("Expanded Expression");
        operationDescriptionArea = createGenericText("Description");

        //Operations Tree
        ExpressionNodeTreeView treeView = new ExpressionNodeTreeView(nodes, (descriptor, clicks) -> handleNodeInsertion(descriptor, clicks));

        treeView.setMinimumSize(new Dimension(150, 100));

        //Creates right hand side typing textBox and evaluationLabel

        textBox = new ExpressionNodeTextBox();
        textBox.setTextUpdateListener(this::handleTextUpdate);
        evaluationLabel = createEvaluationLabel();
        scriptTextArea = createGenericText("Script Format");


        JPanel expressionPanel = new JPanel(new BorderLayout());
        //Split Pane to edit the size of the box where typing happens and the box where the script format of the expression is shown.
        scriptScrollPane = new JScrollPane(scriptTextArea);
        expressionPreviewAndScript = new JSplitPane(JSplitPane.VERTICAL_SPLIT, textBox, scriptScrollPane);
        expressionPanel.add(expressionPreviewAndScript, BorderLayout.CENTER);
        expressionPanel.add(evaluationLabel, BorderLayout.SOUTH);
        expressionPanel.add(formPanel, BorderLayout.NORTH);
        expressionPanel.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 8));


        JButton addButton = new JButton("Add");
        addButton.setToolTipText("Add a new variable to the Variable Table");
        saveButton = new JButton("Save");
        saveButton.setToolTipText("Save changes to the selected variable");
        saveButton.setEnabled(false);
        JCheckBox syntaxType = new JCheckBox("Prefix Syntax?");

        JPanel buttonPanel = new JPanel(new FlowLayout());
        buttonPanel.add(syntaxType);
        buttonPanel.add(addButton);
        buttonPanel.add(saveButton);

        setLayout(new BorderLayout());

        //Left side: tabs for the Variable Table and the Operations tree. Each tab carries its own detail
        //areas underneath (Comment/Expanded Expression for a row, Description for an operation).
        JPanel variableText = new JPanel(new BorderLayout());
        variableText.add(commentTextArea, BorderLayout.NORTH);
        variableText.add(expresssionTextArea, BorderLayout.SOUTH);

        JPanel variablePanel = new JPanel(new BorderLayout());
        variablePanel.add(variableView, BorderLayout.CENTER);
        variablePanel.add(variableText, BorderLayout.SOUTH);
        variablePanel.setMinimumSize(new Dimension(150, 100));

        JPanel operationsPanel = new JPanel(new BorderLayout());
        operationsPanel.add(treeView, BorderLayout.CENTER);
        operationsPanel.add(operationDescriptionArea, BorderLayout.SOUTH);
        operationsPanel.setMinimumSize(new Dimension(150, 100));

        JTabbedPane tabbedPane = new JTabbedPane();
        tabbedPane.add("Variable Table", variablePanel);
        tabbedPane.add("Operations", operationsPanel);
        tabbedPane.setMinimumSize(new Dimension(150, 100));

        //Right side: where expression building takes place
        JPanel rightPanel = new JPanel(new BorderLayout());
        rightPanel.add(expressionPanel, BorderLayout.CENTER);
        rightPanel.add(buttonPanel, BorderLayout.SOUTH);

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, tabbedPane, rightPanel);
        splitPane.setDividerLocation(400);
        splitPane.setResizeWeight(0.5);

        add(splitPane, BorderLayout.CENTER);

        //ADDING AND SETTING LISTENER SECTION

        addButton.addActionListener(e -> {
            try {
                addRow();
            } catch (Exception ex) {
                showProblem("Add failed: " + describe(ex));
            }
        });

        saveButton.addActionListener(e -> {
            try {
                saveRow();
            } catch (Exception ex) {
                showProblem("Save failed: " + describe(ex));
            }
        });

        //listener that updates Expression Preview to the corresponding sytax based on checkBox
        syntaxType.addActionListener(new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (currentExpression != null) {
                    if (syntaxType.isSelected()) {
                        textBox.setInfixSyntax(false);
                    } else {
                        textBox.setInfixSyntax(true);
                    }
                    textBox.setExpressionNodeText(currentExpression);
                }
            }
        });
        //sets a listener which allows ExpressionNodeExplorer to update if variableView is updated
        variableView.setVariableTableListener(new VariableTableListener() {
            @Override
            public void getExpressionText(int row) {
                //textBox.setNodeText(e.getExpressionNode());
                ExpressionEntry e = expressionController.getExpressions().get(row);
//                ExpressionOperator op = e.getExpressionNode().Operator();
//                ExpressionType t = e.getExpressionNode().resultType();
//                DisplayNode dn = new DisplayNode() {
//                    @Override
//                    public String displayName(boolean infix) {
//                        return infix ? op.getInfixName() : op.getPrefixName();
//                    }
//                    @Override
//                    public String category() {
//                        return op.getCategory();
//                    }
//                    @Override
//                    public String defaultSyntax(boolean infix) {
//                        return infix ? op.getInfixSyntax() : op.getPrefixSyntax();
//                    }
//                    @Override
//                    public List<ExpressionType> getExpressionResultTypes() {
//                        List<ExpressionType> result = new ArrayList<>();
//                        result.add(t);
//                        return result;
//                    }
//                    @Override
//                    public ExpressionOperator getOperator() {
//                        return op;
//                    }
//                };
                textBox.insertVariableAtCursor(e);
                //nameField.setText(e.getName());
            }

            @Override
            public void rowDeleted(int row) {
                ExpressionEntry removed = expressionController.getExpression(row);
                if (listener != null && removed.variableType().equals("Updatable Variable")) {
                    listener.releaseUpdatable(removed.name());
                }
                expressionController.removeExpression(row);
                refreshVariableView();
            }

            @Override
            public void editRequested(int row) {
                loadRowForEditing(row);
            }

            @Override
            public void rowSelected(int row) {
                if (!hasUnsavedEdits()) {
                    loadRowForEditing(row);
                }
            }

            @Override
            public void getTextComment(int row) {
                showRowDetails(row);
            }

            @Override
            public void rowMoved(int fromRow, int toRow) {
                expressionController.moveExpression(fromRow, toRow);
                refreshVariableView();
            }
        });

        formPanel.setListener(new AddVariablePanelListener() {
            @Override
            public String importRequested() {
                if (listener==null) {
                    return STRING_EMPTY;
                }
                if (wasEditingUpdatable) {
                    //Re-importing replaces the previously-confirmed variable this row was tracking.
                    //Only saveRow(), on an actual save, should mutate the host's map; releasing here would invalidate
                    // the still-valid original entry if this edit is abandoned before saving.
                    importChanged=true;
                }
                wasEditingUpdatable = false;
                oldName = STRING_EMPTY;
                String imported = listener.importUpdatable();
                if (imported != null && !imported.isBlank()) {
                    freshImport = true;
                }
                return imported;
            }

            @Override
            public void discardImport() {
                freshImport = false;
                if (listener==null) {
                    return;
                }
                listener.discardImport();
            }

            @Override
            public void hideScript(boolean constantOrUpdatable) {
                scriptScrollPane.setVisible(constantOrUpdatable);
                expressionPreviewAndScript.revalidate();
                SwingUtilities.invokeLater(() ->
                        expressionPreviewAndScript.setDividerLocation(constantOrUpdatable ? 0.2 : 0.7));
            }

            @Override
            public void constantBorder() {
                textBox.setBorder("Constant Value");
            }

            @Override
            public void updatableBorder() {
                textBox.setBorder("Default Value");
            }

            @Override
            public void expressionBorder() {
                textBox.setBorder("Expression Editor");
            }
        });

        markPanelClean();
    }

    private void loadRowForEditing(int row) {
        ExpressionEntry e = expressionController.getExpression(row);
        if (e.variableType().equals("Updatable Variable")) {
            wasEditingUpdatable = true;
            oldName = e.name();
        } else {
            wasEditingUpdatable = false;
            oldName = STRING_EMPTY;
        }
        importChanged = false;
        pendingEdit = new AddVariablePanel.Result(e.name(), e.comment(), e.variableType(), e.expression());
        formPanel.setPrefill(pendingEdit);
        freshImport = false;
        if (e.variableType().equals("Updatable Variable")) {
            textBox.setText(String.valueOf(e.defaultValue()));
        } else {
            textBox.setText(e.expression());
        }
        loadedName = e.name();
        saveButton.setEnabled(true);
        markPanelClean();
    }

    private void clearPanel() {
        wasEditingUpdatable = false;
        oldName = STRING_EMPTY;
        importChanged = false;
        pendingEdit = null;
        formPanel.reset();
        freshImport = false;
        textBox.setText(STRING_EMPTY);
        commentTextArea.setText(STRING_EMPTY);
        expresssionTextArea.setText(STRING_EMPTY);
        loadedName = null;
        saveButton.setEnabled(false);
        markPanelClean();
    }

    private void showRowDetails(int row) {
        ExpressionEntry e = expressionController.getExpression(row);
        commentTextArea.setText(e.comment());
        expresssionTextArea.setText(e.expression());
    }

    private void markPanelClean() {
        cleanPreviewText = textBox.getExpression();
        cleanForm = formPanel.getResult();
    }

    private boolean hasUnsavedEdits() {
        return !textBox.getExpression().equals(cleanPreviewText) || !formPanel.getResult().equals(cleanForm);
    }
    /**
     * The File menu (currently just Save) built for this panel.
     * Note: As a JPanel, it has no window of its own to hang a menu bar off of, an embedding app can attach this to its own JFrame/JDialog via
     * setJMenuBar if it needs the shortcut, or ignore it and drive saving through save() directly using its own menu.
     */
    public JMenuBar getMenuBar() {
        return menuBar;
    }

    /**
     * Persists the variable database to disk. Safe to call directly, an embedding app can trigger a save on its own close/dispose path.
     */
    public void save() {
        try {
            expressionController.save();
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Failed to save variables: " + ex.getMessage(), "Save Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    /**
     * Prompts to save before closing (Yes/No/Cancel) and saves if requested. This panel doesn't own a
     * window, so it can't veto a close by itself — host apps should call this from their own
     * close/dispose handling and only proceed with closing (dispose, System.exit, etc.) if it returns
     * {@code true}.
     */
    public boolean confirmSaveOnClose() {
        int choice = JOptionPane.showConfirmDialog(this, "Save changes before closing?", "Confirm Save",
                JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (choice == JOptionPane.CANCEL_OPTION || choice == JOptionPane.CLOSED_OPTION) {
            return false;
        }
        if (choice == JOptionPane.YES_OPTION) {
            save();
        }
        return true;
    }

    //Builds the row described by the right-hand panel. Returns null, after saying why in the evaluation
    //label, if it isn't valid yet.
    private EditEvent buildEditEvent(AddVariablePanel.Result form) throws Exception {
        boolean updatable = form.variableType().equals("Updatable Variable");
        String expression = updatable ? form.expression() : textBox.getExpression();

        if (form.name().isBlank()) {
            showProblem("Enter a name for the variable.");
            return null;
        }
        if (updatable && form.expression().isBlank()) {
            showProblem("Import a variable for this " + VariableTypeLabels.display(form.variableType()) + ".");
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
        EditEvent ev = expressionController.createEditEvent(this, form.name(), expression, form.comment(), form.variableType(), textBox.getExpression());
        if (ev == null) {
            showProblem(updatable ? "The default value could not be parsed." : "The expression could not be parsed.");
        }
        return ev;
    }

    private void addRow() throws Exception {
        AddVariablePanel.Result form = formPanel.getResult();
        if (indexOfName(form.name()) >= 0) {
            showProblem("A variable named \"" + form.name() + "\" already exists. Use Save to change it.");
            return;
        }
        boolean updatable = form.variableType().equals("Updatable Variable");
        if (updatable && !freshImport) {
            showProblem("Import a variable before adding a new " + VariableTypeLabels.display(form.variableType()) + ".");
            return;
        }
        EditEvent ev = buildEditEvent(form);
        if (ev == null) {
            return;
        }
        if (listener != null) {
            if (updatable) {
                listener.confirmUpdatableSaved(form.name());
            }
            listener.changesMade();
        }
        expressionController.putExpression(ev);
        finishRowChange(form.name());
    }

    //"Save": writes the panel back to the row that is loaded, renaming it in place if the name changed.
    private void saveRow() throws Exception {
        int row = loadedName == null ? -1 : indexOfName(loadedName);
        if (row < 0) {
            showProblem("Select a row to save, or use Add for a new variable.");
            return;
        }
        AddVariablePanel.Result form = formPanel.getResult();
        int clash = indexOfName(form.name());
        if (clash >= 0 && clash != row) {
            showProblem("A variable named \"" + form.name() + "\" already exists.");
            return;
        }
        EditEvent ev = buildEditEvent(form);
        if (ev == null) {
            return;
        }
        boolean stillUpdatable = form.variableType().equals("Updatable Variable");
        if (listener!=null){
            if (wasEditingUpdatable) {
                if (!stillUpdatable) {
                    //Converted away from Updatable Variable, delete the host's entry
                    listener.releaseUpdatable(oldName);
                } else if (importChanged) {
                    //Re-imported: the old entry is being fully replaced by a different host variable name.
                    listener.releaseUpdatable(oldName);
                    listener.confirmUpdatableSaved(form.name());
                } else if (!oldName.equals(form.name())) {
                    //Same host variable, only the local display name changed — re-key it in place.
                    //Not paired with confirmUpdatableSaved: no fresh import happened this session, so
                    //the host has nothing new to stage/confirm, only a key to move.
                    listener.replace(oldName, form.name());
                } //else: same host variable, same name — nothing changed, no signal needed.
            } else if (stillUpdatable) {
                //Brand-new Updatable Variable row (or one just switched to this type), backed by a
                //fresh import from this session.
                listener.confirmUpdatableSaved(form.name());
            }
            listener.changesMade();
        }
        expressionController.putExpression(ev, row);
        finishRowChange(form.name());
    }

    //After Add/Save: select the row and keep it loaded in the right-hand panel.
    private void finishRowChange(String name) {
        refreshVariableView();
        int savedRow = indexOfName(name);
        if (savedRow >= 0) {
            variableView.selectRow(savedRow);
            showRowDetails(savedRow);
            loadRowForEditing(savedRow);
        } else {
            clearPanel();
        }
    }

    private static String describe(Exception e) {
        Throwable t = e.getCause() != null ? e.getCause() : e;
        return t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
    }

    private void showProblem(String message) {
        evaluationLabel.setText(message);
        evaluationLabel.setForeground(new Color(0xD3, 0x2F, 0x2F));
    }

    private int indexOfName(String name) {
        List<ExpressionEntry> rows = expressionController.getExpressions();
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).name().equals(name)) {
                return i;
            }
        }
        return -1;
    }

    //Recomputes which rows reference a variable not defined by an earlier row, then repaints the table.
    private void refreshVariableView() {
        variableView.setInvalidRows(expressionController.revalidateRows());
        variableView.refresh();
    }


    private JLabel createEvaluationLabel() {
        JLabel label = new JLabel("Evaluation: N/A");
        label.setBorder(BorderFactory.createEmptyBorder(6, 12, 6, 12));
        label.setFont(new Font("SansSerif", Font.BOLD, 14));
        label.setForeground(new Color(0x2C, 0x5F, 0x8A));
        label.setBackground(new Color(0xF5, 0xF5, 0xF5));
        label.setOpaque(true);
        return label;
    }

    private JTextArea createGenericText(String name) {
        JTextArea genericText = new JTextArea();
        genericText.setEditable(false);
        genericText.setFont(new Font("Monospaced", Font.PLAIN, 14));
        genericText.setBackground(new Color(245, 245, 245));
        genericText.setLineWrap(true);
        genericText.setWrapStyleWord(true);
        genericText.setBorder(new EmptyBorder(8, 8, 8, 8));
        genericText.setText(STRING_EMPTY);
        genericText.setBorder(BorderFactory.createTitledBorder(name));
        return genericText;
    }

    //called for every update in ExpressionPreview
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

    //Inserts nodes into ExpressionPreview when tree components are clicked
    private void handleNodeInsertion(DisplayNode descriptor, int clicks) {
        try {
            operationDescriptionArea.setText(descriptor.getDescription());
            if (clicks == 2) {
                textBox.insertNodeAtCursor(descriptor);
            }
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

            // If fallback also fails, show error in the label
            handleError(e, "Insert Error");
        }
    }

    //Called when ExpressionPreview is edited
    private void updateEvaluationLabel() {
        if (currentExpression == null) {
            evaluationLabel.setText("Evaluation: N/A");
            evaluationLabel.setForeground(new Color(0x2C, 0x5F, 0x8A));
            return;
        }
        try {
            Object result = expressionController.evaluateSafely(currentExpression);
            evaluationLabel.setText("Evaluation: " + (result != null ? result : "null"));
            evaluationLabel.setForeground(new Color(0x4C, 0xAF, 0x50));
        } catch (Exception e) {
            handleError(e, "Evaluation Error");
        }
    }

    //Also called when ExpressionPreview is edited
    private void updateScriptTextArea(String text) {
        if (currentExpression == null) {
            scriptTextArea.setText("N/A");
        }
        else {
            scriptTextArea.setText(ExpressionFormatter.scriptPrint(text));
        }
    }



    //Error handling method to update evaluationLabel
    private void handleError(Exception e, String context) {
        String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
        if (e.getCause() != null) {
            Throwable cause = e.getCause();
            msg = cause.getMessage() != null ? cause.getMessage() : cause.getClass().getSimpleName();
        }
        evaluationLabel.setText("Evaluation: " + context + " (" + msg + ")");
        evaluationLabel.setForeground(new Color(0xD3, 0x2F, 0x2F));
        currentExpression = null;
    }

    //Helper method to load data through an outside source that saved the table rows
    public void setExpressions(List<ExpressionEntry> db){
        expressionController.setExpressions(db);
        variableView.setData(expressionController.getExpressions());
        refreshVariableView();
        //a new set of rows (e.g. the host switched to another state variable): nothing from before is loaded
        clearPanel();
    }

    //Helper method to allow saving of expression rows to external variable
    public List<ExpressionEntry> getExpressions() {
        return expressionController.getExpressions();
    }

    //Deprecated, not really needed
    public DataProvider getDataProvider() {
        return expressionController.getDataProvider();
    }

    //Method calls within Explorer cause flags to be raised elsewhere
    public void setExplorerListener(ExplorerListener listener){
        this.listener = listener;
    }
}