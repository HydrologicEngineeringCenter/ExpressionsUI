package expression.builder.view;

import expression.builder.controller.ExpressionController;
import expression.builder.model.ExpressionNodeRegistry;
import expression.builder.model.VariableTypeLabels;
import usace.hec.expressions.*;

import javax.swing.*;
import javax.swing.border.EmptyBorder;

import expression.builder.model.ExpressionEntry;


import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.List;

public class ExpressionNodeExplorer extends JPanel{
    private final static String STRING_EMPTY = "";
    private JTextArea commentTextArea;
    private JTextArea expresssionTextArea;
    private JTextArea operationDescriptionArea;
    private JButton saveButton;
    private VariableTableView variableView;
    private ExpressionController expressionController;
    private JFrame frame;
    private JMenuBar menuBar;
    //Right-hand panel: edits the row that is loaded from the Variable Table
    private VariableEditorPanel editor;
    //The Add Variable dialog's panel while that dialog is open, otherwise null
    private VariableEditorPanel addEditor;
    private JDialog addDialog;
    private final JPanel rightPanel = new JPanel(new BorderLayout());
    private final java.util.List<Component> disabledEditorControls = new java.util.ArrayList<>();
    private boolean infixSyntax = true;

    //NOT IMPLEMENTED IN LIBRARY, software that uses this library must implement an Explorer listener

    private ExplorerListener listener = new ExplorerListener() {
        //DUMMY EXPLORER LISTENER, DOES NOTHING
        @Override
        public String importUpdatable() {
            return "...";
        }

        @Override
        public InputDefinition defineInput(String editingName) {
            return new InputDefinition("Example Reservoir-Pool Elevation, Current Value", "Example Reservoir-Pool Elevation");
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

    private String loadedName;
    private String nameBeforeClick;
    private int caretBeforeClick;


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

        //Right hand side: the Variable form over the Expression Editor, Script Format and Evaluation line
        editor = new VariableEditorPanel(expressionController, () -> listener);
        editor.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 8));

        JButton addButton = new JButton("Add...");
        addButton.setToolTipText("Add a new variable to the Variable Table");
        saveButton = new JButton("Save");
        saveButton.setToolTipText("Save changes to the selected variable");
        JCheckBox syntaxType = new JCheckBox("Prefix Syntax?");

        JPanel buttonPanel = new JPanel(new FlowLayout());
        buttonPanel.add(syntaxType);
        buttonPanel.add(saveButton);

        JPanel tableButtonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        tableButtonPanel.add(addButton);

        setLayout(new BorderLayout());

        //Left side: tabs for the Variable Table and the Operations tree. Each tab carries its own detail
        //areas underneath (Comment/Expanded Expression for a row, Description for an operation).
        JPanel variableText = new JPanel(new BorderLayout());
        variableText.add(tableButtonPanel, BorderLayout.NORTH);
        variableText.add(commentTextArea, BorderLayout.CENTER);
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

        rightPanel.add(editor, BorderLayout.CENTER);
        rightPanel.add(buttonPanel, BorderLayout.SOUTH);

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, tabbedPane, rightPanel);
        splitPane.setDividerLocation(400);
        splitPane.setResizeWeight(0.5);

        add(splitPane, BorderLayout.CENTER);

        //ADDING AND SETTING LISTENER SECTION

        addButton.addActionListener(e -> showAddDialog());

        saveButton.addActionListener(e -> {
            if (saveRow()) {
                finishRowChange(loadedName, false);
            }
        });

        //listener that updates the Expression Editors to the corresponding syntax based on checkBox
        syntaxType.addActionListener(e -> {
            infixSyntax = !syntaxType.isSelected();
            editor.setInfixSyntax(infixSyntax);
            if (addEditor != null) {
                addEditor.setInfixSyntax(infixSyntax);
            }
        });
        //sets a listener which allows ExpressionNodeExplorer to update if variableView is updated
        variableView.setVariableTableListener(new VariableTableListener() {
            @Override
            public void getExpressionText(int row) {
                insertIntoExpression(row);
            }

            @Override
            public void rowDeleted(int row) {
                String selectedName = selectedRowName();
                ExpressionEntry removed = expressionController.getExpression(row);
                if (listener != null && removed.variableType().equals("Updatable Variable")) {
                    listener.releaseUpdatable(removed.name());
                }
                expressionController.removeExpression(row);
                refreshVariableView(selectedName);
                if (listener != null) {
                    listener.changesMade();
                }
            }

            @Override
            public void rowSelected(int row) {
                syncEditorSelection(row);
            }

            @Override
            public void rowClickStarted() {
                nameBeforeClick = loadedName;
                caretBeforeClick = editor.getCaretPosition();
            }

            @Override
            public void rowDoubleClicked(int row) {
                if (addEditor == null) {
                    int previousRow = nameBeforeClick == null ? -1 : indexOfName(nameBeforeClick);
                    if (previousRow < 0 || previousRow == row || variableView.getSelectedRow() != row) {
                        return;
                    }
                    variableView.selectRow(previousRow);
                    editor.setCaretPosition(caretBeforeClick);
                }
                insertIntoExpression(row);
            }

            @Override
            public void getTextComment(int row) {
                showRowDetails(row);
            }

            @Override
            public void rowMoved(int fromRow, int toRow) {
                if (toRow == fromRow || toRow == fromRow + 1 || !confirmLeavingRow()) {
                    return;
                }
                String problem = expressionController.checkMove(fromRow, toRow);
                if (problem != null) {
                    JOptionPane.showMessageDialog(ExpressionNodeExplorer.this, problem, "Can't Move Variable", JOptionPane.WARNING_MESSAGE);
                    return;
                }
                String selectedName = selectedRowName();
                expressionController.moveExpression(fromRow, toRow);
                refreshVariableView(selectedName);
                if (loadedName != null && (editor.hasUnsavedEdits() || editor.hasFreshImport())) {
                    // A successful Save cleans the form. Any remaining edits were discarded.
                    loadRowForEditing(indexOfName(loadedName));
                }
                if (listener != null) {
                    listener.changesMade();
                }
            }
        });
        updateEditorEnabled();
    }

    private String selectedRowName() {
        int row = variableView.getSelectedRow();
        return row < 0 ? null : expressionController.getExpression(row).name();
    }

    private void syncEditorSelection(int row) {
        if (addEditor != null) {
            return;
        }
        if (row < 0) {
            clearPanel();
        } else if (!expressionController.getExpression(row).name().equals(loadedName)) {
            if (!confirmLeavingRow()) {
                variableView.selectRow(indexOfName(loadedName));
                return;
            }
            // Saving refreshes the table and reselects the saved row.
            if (variableView.getSelectedRow() != row) {
                variableView.selectRow(row);
                return;
            }
            loadRowForEditing(row);
        }
    }

    private boolean confirmLeavingRow() {
        if (loadedName == null || (!editor.hasUnsavedEdits() && !editor.hasFreshImport())) {
            return true;
        }
        String[] options = {"Save", "Discard", "Cancel"};
        int choice = JOptionPane.showOptionDialog(this,
                "Save changes to \"" + loadedName + "\" before leaving this row?",
                "Unsaved Variable Changes", JOptionPane.YES_NO_CANCEL_OPTION,
                JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
        if (choice == JOptionPane.YES_OPTION && saveRow()) {
            finishRowChange(loadedName, false);
            return true;
        }
        return choice == JOptionPane.NO_OPTION;
    }

    private void loadRowForEditing(int row) {
        ExpressionEntry entry = expressionController.getExpression(row);
        editor.discardUnsavedImport();
        editor.load(entry);
        loadedName = entry.name();
        updateEditorEnabled();
    }

    private void insertIntoExpression(int row) {
        VariableEditorPanel target = activeEditor();
        if (target.isEnabled()) {
            target.insertVariable(expressionController.getExpression(row));
        }
    }

    //Where the Variable Table and Operations tree insert: the Add Variable dialog while it is open.
    private VariableEditorPanel activeEditor() {
        return addEditor != null ? addEditor : editor;
    }

    private void clearPanel() {
        editor.discardUnsavedImport();
        editor.clear();
        commentTextArea.setText(STRING_EMPTY);
        expresssionTextArea.setText(STRING_EMPTY);
        loadedName = null;
        updateEditorEnabled();
    }

    private void updateEditorEnabled() {
        if (loadedName != null && addEditor == null) {
            disabledEditorControls.forEach(component -> component.setEnabled(true));
            disabledEditorControls.clear();
        } else if (rightPanel.isEnabled()) {
            disableEditorControls(rightPanel);
        }
    }

    private void showRowDetails(int row) {
        ExpressionEntry e = expressionController.getExpression(row);
        commentTextArea.setText(e.comment());
        expresssionTextArea.setText(e.expression());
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

    //"Add..." under the table: opens the Add Variable dialog. It isn't modal, so the Variable Table and the
    //Operations tree can still insert into it with a double-click.
    private void showAddDialog() {
        if (addDialog != null) {
            addDialog.toFront();
            return;
        }
        if (!confirmLeavingRow()) {
            return;
        }
        if (loadedName != null && (editor.hasUnsavedEdits() || editor.hasFreshImport())) {
            loadRowForEditing(indexOfName(loadedName));
        }

        addEditor = new VariableEditorPanel(expressionController, () -> listener);
        addEditor.setTitle("Add Variable");
        addEditor.setInfixSyntax(infixSyntax);
        updateEditorEnabled();

        Window owner = SwingUtilities.getWindowAncestor(this);
        JDialog dialog = new JDialog(owner, "Add Variable", Dialog.ModalityType.MODELESS);
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);

        JLabel hint = new JLabel("Double-click a Variable Table row or an operation to insert it.");
        hint.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0));
        JButton add = new JButton("Add");
        JButton cancel = new JButton("Cancel");
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(add);
        buttons.add(cancel);
        JPanel south = new JPanel(new BorderLayout());
        south.add(hint, BorderLayout.WEST);
        south.add(buttons, BorderLayout.EAST);

        JPanel content = new JPanel(new BorderLayout());
        content.setBorder(BorderFactory.createEmptyBorder(8, 8, 0, 8));
        content.add(addEditor, BorderLayout.CENTER);
        content.add(south, BorderLayout.SOUTH);
        dialog.setContentPane(content);
        dialog.getRootPane().setDefaultButton(add);

        add.addActionListener(e -> {
            try {
                String name = addRow(addEditor);
                if (name != null) {
                    closeAddDialog(false);
                    finishRowChange(name, true);
                }
            } catch (Exception ex) {
                addEditor.showProblem("Add failed: " + VariableEditorPanel.describe(ex));
            }
        });
        cancel.addActionListener(e -> closeAddDialog(true));
        dialog.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                closeAddDialog(true);
            }
        });

        addDialog = dialog;
        //sized to fit the form plus an Expression Editor with room to type in
        dialog.pack();
        dialog.setSize(Math.max(700, dialog.getWidth()), dialog.getHeight());
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
        addEditor.resetSplit();
        addEditor.focusName();
    }

    private void disableEditorControls(Component component) {
        if (component.isEnabled()) {
            disabledEditorControls.add(component);
            component.setEnabled(false);
        }
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                disableEditorControls(child);
            }
        }
    }

    private void closeAddDialog(boolean discard) {
        if (addDialog == null) {
            return;
        }
        if (discard) {
            addEditor.discardUnsavedImport();
        }
        JDialog dialog = addDialog;
        addDialog = null;
        addEditor = null;
        dialog.dispose();
        if (discard) {
            syncEditorSelection(variableView.getSelectedRow());
        }
        updateEditorEnabled();
    }

    //Adds the variable described by the given panel as a new row. Returns its name, or null (after saying
    //why in that panel) if it couldn't be added.
    private String addRow(VariableEditorPanel from) throws Exception {
        AddVariablePanel.Result form = from.getForm();
        if (indexOfName(form.name()) >= 0) {
            from.showProblem("A variable named \"" + form.name() + "\" already exists. Pick a different name.");
            return null;
        }
        boolean updatable = from.isInput();
        if (updatable && !from.hasFreshImport()) {
            from.showProblem("Click Define... before adding a new " + VariableTypeLabels.display(form.variableType()) + ".");
            return null;
        }
        EditEvent ev = from.buildEditEvent();
        if (ev == null) {
            return null;
        }
        if (listener != null) {
            if (updatable) {
                listener.confirmUpdatableSaved(form.name());
            }
            listener.changesMade();
        }
        expressionController.putExpression(ev);
        return form.name();
    }

    //"Save": writes the panel back to the row that is loaded, renaming it in place if the name changed.
    private boolean saveRow() {
        try {
            return applyRowEdits();
        } catch (Exception ex) {
            editor.showProblem("Save failed: " + VariableEditorPanel.describe(ex));
            return false;
        }
    }

    private boolean applyRowEdits() throws Exception {
        int row = loadedName == null ? -1 : indexOfName(loadedName);
        if (row < 0) {
            editor.showProblem("Select a row to save, or use Add... for a new variable.");
            return false;
        }
        AddVariablePanel.Result form = editor.getForm();
        int clash = indexOfName(form.name());
        if (clash >= 0 && clash != row) {
            editor.showProblem("A variable named \"" + form.name() + "\" already exists.");
            return false;
        }
        EditEvent ev = editor.buildEditEvent();
        if (ev == null) {
            return false;
        }
        boolean stillUpdatable = editor.isInput();
        boolean wasEditingUpdatable = editor.wasEditingUpdatable();
        String oldName = editor.oldName();
        if (listener!=null){
            if (wasEditingUpdatable) {
                if (!stillUpdatable) {
                    //Converted away from Updatable Variable, delete the host's entry
                    listener.releaseUpdatable(oldName);
                } else if (editor.importChanged()) {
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
        //A successfully saved input is now owned by its row, so a reload must not discard it.
        editor.markImportSaved();
        editor.markClean();
        if (loadedName.equals(nameBeforeClick)) {
            nameBeforeClick = form.name();
        }
        loadedName = form.name();
        return true;
    }

    private void finishRowChange(String name, boolean revealRow) {
        refreshVariableView();
        int savedRow = indexOfName(name);
        if (revealRow) {
            variableView.revealRow(savedRow);
        }
        variableView.selectRow(savedRow);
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
        refreshVariableView(null);
    }

    private void refreshVariableView(String selectedName) {
        variableView.setInvalidRows(expressionController.revalidateRows());
        if (selectedName == null) {
            variableView.refresh();
        } else {
            variableView.refreshKeepingSelection(indexOfName(selectedName));
        }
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

    //Shows an operation's description on a click, and inserts it on a double-click
    private void handleNodeInsertion(DisplayNode descriptor, int clicks) {
        operationDescriptionArea.setText(descriptor.getDescription());
        VariableEditorPanel target = activeEditor();
        if (clicks == 2 && target.isEnabled()) {
            target.insertNode(descriptor);
        }
    }

    //Helper method to load data through an outside source that saved the table rows
    public void setExpressions(List<ExpressionEntry> db){
        //a new set of rows (e.g. the host switched to another state variable): nothing from before is loaded
        closeAddDialog(true);
        expressionController.setExpressions(db);
        variableView.setData(expressionController.getExpressions());
        refreshVariableView();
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
