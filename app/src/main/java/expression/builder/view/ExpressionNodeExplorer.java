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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ExpressionNodeExplorer extends JPanel{
    private final static String STRING_EMPTY = "";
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
    //Unsaved edits to rows other than the one loaded in the editor, by the row's saved name. Save applies them all.
    private final Map<String, VariableEditorPanel.Draft> drafts = new HashMap<>();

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

        operationDescriptionArea = createGenericText("Description");

        //Operations Tree
        ExpressionNodeTreeView treeView = new ExpressionNodeTreeView(nodes, (descriptor, clicks) -> handleNodeInsertion(descriptor, clicks));

        treeView.setMinimumSize(new Dimension(150, 100));

        //Right hand side: the Variable form over the Expression Editor, Script Format and Evaluation line
        editor = new VariableEditorPanel(expressionController, () -> listener);
        editor.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 8));
        editor.setOtherUnsavedInput(() -> unsavedInputExcept(loadedName));
        variableView.setEditedComment(this::editedComment);

        JButton addButton = new JButton("Add...");
        addButton.setToolTipText("Add a new variable to the Variable Table");
        saveButton = new JButton("Save");
        saveButton.setToolTipText("Save the changes made to all variables");
        JCheckBox syntaxType = new JCheckBox("Prefix Syntax?");

        JPanel buttonPanel = new JPanel(new FlowLayout());
        buttonPanel.add(syntaxType);

        //Add... and Save sit under the table: Save applies the edits made to every row, not just the loaded one
        JPanel tableButtonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        tableButtonPanel.add(addButton);
        tableButtonPanel.add(saveButton);

        setLayout(new BorderLayout());

        //Left side: tabs for the Variable Table and the Operations tree (with an operation's Description underneath).
        JPanel variablePanel = new JPanel(new BorderLayout());
        variablePanel.add(variableView, BorderLayout.CENTER);
        variablePanel.add(tableButtonPanel, BorderLayout.SOUTH);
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

        saveButton.addActionListener(e -> saveChanges());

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
                //the row's unsaved edits go with it
                if (removed.name().equals(loadedName)) {
                    editor.discardUnsavedImport();
                    editor.clear();
                    loadedName = null;
                }
                VariableEditorPanel.Draft draft = drafts.remove(removed.name());
                if (listener != null && draft != null && draft.freshImport()) {
                    listener.discardImport();
                }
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
            public void rowMoved(int fromRow, int toRow) {
                if (toRow == fromRow || toRow == fromRow + 1) {
                    return;
                }
                String problem = expressionController.checkMove(fromRow, toRow);
                if (problem != null) {
                    JOptionPane.showMessageDialog(ExpressionNodeExplorer.this, problem, "Can't Move Variable", JOptionPane.WARNING_MESSAGE);
                    return;
                }
                String selectedName = selectedRowName();
                expressionController.moveExpression(fromRow, toRow);
                //unsaved edits are kept by name, so they move with their rows
                refreshVariableView(selectedName);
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
        //leaving a row keeps its unsaved edits as a draft; Save applies them
        if (row < 0) {
            stashEditor();
            clearPanel();
        } else if (!expressionController.getExpression(row).name().equals(loadedName)) {
            stashEditor();
            loadRowForEditing(row);
        }
    }

    //Keeps the loaded row's unsaved edits as a draft before another row (or none) is loaded.
    private void stashEditor() {
        if (loadedName == null) {
            return;
        }
        if (editor.hasUnsavedEdits() || editor.hasFreshImport()) {
            drafts.put(loadedName, editor.toDraft());
            //tells the host there is something to save
            if (listener != null) {
                listener.changesMade();
            }
        } else {
            drafts.remove(loadedName);
        }
    }

    //Loads a row, with its unsaved edits if it has a draft. The loaded row's edits then live in the editor.
    private void loadRowForEditing(int row) {
        ExpressionEntry entry = expressionController.getExpression(row);
        VariableEditorPanel.Draft draft = drafts.remove(entry.name());
        if (draft != null) {
            editor.restore(entry, draft);
        } else {
            editor.load(entry);
        }
        loadedName = entry.name();
        updateEditorEnabled();
        updateModifiedRows();
    }

    //The host holds one unsaved Input definition at a time: names the row (other than `except`) that has it, if any.
    private String unsavedInputExcept(String except) {
        for (Map.Entry<String, VariableEditorPanel.Draft> d : drafts.entrySet()) {
            if (d.getValue().freshImport() && !d.getKey().equals(except)) {
                return d.getKey();
            }
        }
        return null;
    }

    //A row's comment as edited but not saved (from the editor for the loaded row), or null if the row has no unsaved edits.
    private String editedComment(int row) {
        String name = expressionController.getExpression(row).name();
        if (name.equals(loadedName)) {
            return editor.hasUnsavedEdits() || editor.hasFreshImport() ? editor.getForm().comment() : null;
        }
        VariableEditorPanel.Draft draft = drafts.get(name);
        return draft == null ? null : draft.form().comment();
    }

    //Marks the rows with unsaved edits in the table.
    private void updateModifiedRows() {
        Set<Integer> rows = new HashSet<>();
        for (String name : drafts.keySet()) {
            int row = indexOfName(name);
            if (row >= 0) {
                rows.add(row);
            }
        }
        if (loadedName != null && (editor.hasUnsavedEdits() || editor.hasFreshImport()) && indexOfName(loadedName) >= 0) {
            rows.add(indexOfName(loadedName));
        }
        variableView.setModifiedRows(rows);
    }

    /**
     * @return {@code true} if any variable has edits that haven't been saved (see {@link #saveChanges()})
     */
    public boolean hasUnsavedChanges() {
        return !drafts.isEmpty() || (loadedName != null && (editor.hasUnsavedEdits() || editor.hasFreshImport()));
    }

    /**
     * Saves the edits made to every variable, top to bottom, so {@link #getExpressions()} includes them. A host
     * should call this before reading the rows when its own OK/Apply is pressed.
     *
     * @return {@code true} if everything was saved; otherwise the first row that couldn't be is loaded in the
     * editor with the reason on its Evaluation line, and it and the rows after it keep their unsaved edits
     */
    public boolean saveChanges() {
        stashEditor();
        String showName = loadedName;
        List<String> pending = new ArrayList<>();
        for (ExpressionEntry entry : expressionController.getExpressions()) {
            if (drafts.containsKey(entry.name())) {
                pending.add(entry.name());
            }
        }
        drafts.keySet().retainAll(pending);
        for (String name : pending) {
            loadedName = name;
            editor.restore(expressionController.getExpression(indexOfName(name)), drafts.remove(name));
            boolean saved;
            try {
                saved = applyRowEdits();
            } catch (Exception ex) {
                editor.showProblem("Save failed: " + VariableEditorPanel.describe(ex));
                saved = false;
            }
            if (!saved) {
                //stay on this row so its problem shows
                refreshVariableView(loadedName);
                updateEditorEnabled();
                updateModifiedRows();
                return false;
            }
            if (name.equals(showName)) {
                showName = loadedName;
            }
        }
        int row = showName == null ? -1 : indexOfName(showName);
        if (row >= 0) {
            loadRowForEditing(row);
        } else {
            editor.clear();
            loadedName = null;
        }
        refreshVariableView(loadedName);
        updateEditorEnabled();
        updateModifiedRows();
        return true;
    }

    //Drops every unsaved edit, e.g. when the host loads a different set of rows.
    private void discardAllEdits() {
        editor.discardUnsavedImport();
        if (listener != null && unsavedInputExcept(null) != null) {
            listener.discardImport();
        }
        drafts.clear();
        editor.clear();
        loadedName = null;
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
        editor.clear();
        loadedName = null;
        updateEditorEnabled();
        updateModifiedRows();
    }

    private void updateEditorEnabled() {
        if (loadedName != null && addEditor == null) {
            disabledEditorControls.forEach(component -> component.setEnabled(true));
            disabledEditorControls.clear();
        } else if (rightPanel.isEnabled()) {
            disableEditorControls(rightPanel);
        }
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
     * Saves every variable's edits (see {@link #saveChanges()}), then persists the variable database to disk. Safe to call
     * directly, an embedding app can trigger a save on its own close/dispose path.
     */
    public void save() {
        saveChanges();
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
        //the loaded row keeps its unsaved edits while the dialog is open
        addEditor = new VariableEditorPanel(expressionController, () -> listener);
        addEditor.setTitle("Add Variable");
        addEditor.setOtherUnsavedInput(() -> editor.hasFreshImport() && loadedName != null ? loadedName : unsavedInputExcept(loadedName));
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

    //Writes the editor back to the row that is loaded, renaming it in place if the name changed.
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
        updateModifiedRows();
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
        discardAllEdits();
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
