package expression.builder.view;

import expression.builder.model.VariableTypeLabels;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;

public final class AddVariablePanel extends JPanel {

    static final String INPUT_TYPE = "Updatable Variable";

    private AddVariablePanelListener listener;


    public record Result(String name, String comment, String variableType, String expression, String defaultValue) {
    }

    private final JTextField nameField = new JTextField(40);
    private final JTextArea commentField = new JTextArea();
    private final JLabel importLabel = new JLabel("Value From: ");
    private final JTextField importField = new JTextField();
    private final JButton importBtn = new JButton("Define...");
    private final JLabel defaultLabel = new JLabel("Default Value: ");
    private final JTextField defaultField = new JTextField(12);
    private final JComboBox<String> typeComboBox = new JComboBox<>();

    /**
     * Shows the Add/Edit Variable Panel, which rests above the Expression Writing panel.
     */
    public AddVariablePanel() {
        importField.setEditable(false);
        defaultField.setToolTipText("Value used to test expressions in the builder. The defined source supplies the value during a compute.");
        commentField.setLineWrap(true);
        commentField.setWrapStyleWord(true);
        typeComboBox.setPreferredSize(new Dimension(150, 20));

        //Initialize comboBox (dropdown component along with some listeners)
        DefaultComboBoxModel<String> typeModel = new DefaultComboBoxModel<>();
        //TODO: convert elements into Enums
        typeModel.addElement("Constant");
        typeModel.addElement(INPUT_TYPE);
        typeModel.addElement("Expression Holder");
        //TODO: Raise a text error if there are two Final Outputs
        typeModel.addElement("Final Output");
        typeComboBox.setModel(typeModel);
        typeComboBox.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                return super.getListCellRendererComponent(list, VariableTypeLabels.display(value), index, isSelected, cellHasFocus);
            }
        });
        typeComboBox.setSelectedIndex(2);

        typeComboBox.addActionListener(e -> {
            if (!isInput() && listener != null) {
                listener.discardImport();
                setImportText("");
            }
            applyTypeVisibility();
        });

        setLayout(new GridBagLayout());
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(4, 4, 4, 4);


        gc.gridx = 0;
        gc.gridy = 0;
        gc.anchor = GridBagConstraints.LINE_END;
        gc.fill = GridBagConstraints.NONE;
        gc.weightx = 0;
        add(new JLabel("Name: "), gc);

        gc.gridx = 1;
        gc.anchor = GridBagConstraints.LINE_START;
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.weightx = 1.0;
        add(nameField, gc);

        gc.gridx = 2;
        gc.fill = GridBagConstraints.NONE;
        gc.weightx = 0;
        add(new JLabel("Variable Type: "), gc);

        gc.gridx = 3;
        add(typeComboBox, gc);

        //Row: Value From [Define...] (Input Variable only)
        gc.gridx = 0;
        gc.gridy = 1;
        gc.anchor = GridBagConstraints.LINE_END;
        add(importLabel, gc);

        gc.gridx = 1;
        gc.gridwidth = 2;
        gc.anchor = GridBagConstraints.LINE_START;
        gc.fill = GridBagConstraints.HORIZONTAL;
        add(importField, gc);

        gc.gridx = 3;
        gc.gridwidth = 1;
        gc.fill = GridBagConstraints.NONE;
        add(importBtn, gc);

        //Row: Default Value (Input Variable only)
        gc.gridx = 0;
        gc.gridy = 2;
        gc.anchor = GridBagConstraints.LINE_END;
        add(defaultLabel, gc);

        gc.gridx = 1;
        gc.anchor = GridBagConstraints.LINE_START;
        add(defaultField, gc);

        //Row: Comments
        gc.gridx = 0;
        gc.gridy = 3;
        gc.anchor = GridBagConstraints.LINE_END;
        add(new JLabel("Comments: "), gc);

        gc.gridx = 1;
        gc.weighty = 1.0; //added weight to allow vertical expansion
        gc.gridwidth = 3;
        gc.fill = GridBagConstraints.BOTH; //fill added to allow expansion
        gc.anchor = GridBagConstraints.LINE_START;
        add(commentField, gc);

        importBtn.addActionListener(e -> {
            if (listener == null) {
                return;
            }

            ExplorerListener.InputDefinition definition = listener.importRequested();
            if (definition == null || definition.description() == null || definition.description().isBlank()) {
                return;
            }
            setImportText(definition.description());
            String suggested = definition.suggestedName();
            if (nameField.getText().isBlank() && suggested != null && !suggested.isBlank()) {
                nameField.setText(suggested);
            }
        });

        defaultField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                defaultChanged();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                defaultChanged();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                defaultChanged();
            }
        });

        setBorder(BorderFactory.createTitledBorder("Variable"));
        reset();
    }

    private boolean isInput() {
        return INPUT_TYPE.equals(typeComboBox.getSelectedItem());
    }

    private void defaultChanged() {
        if (listener != null && isInput()) {
            listener.defaultValueChanged(defaultField.getText());
        }
    }

    private void setImportText(String text) {
        importField.setText(text);
        importField.setCaretPosition(0);
        importField.setToolTipText(text == null || text.isEmpty() ? null : text);
    }

    //Shows the Input Variable rows only for Input Variables and tells the host panel which editor to show.
    private void applyTypeVisibility() {
        boolean input = isInput();
        boolean constant = "Constant".equals(typeComboBox.getSelectedItem());
        importLabel.setVisible(input);
        importField.setVisible(input);
        importBtn.setVisible(input);
        defaultLabel.setVisible(input);
        defaultField.setVisible(input);
        revalidate();
        repaint();
        if (listener != null) {
            listener.showEditor(!input);
            listener.hideScript(!input && !constant);
            if (constant) {
                listener.constantBorder();
            } else if (input) {
                listener.defaultValueChanged(defaultField.getText());
            } else {
                listener.expressionBorder();
            }
        }
    }

    /**
     * Populates the form for editing an existing variable, or clears it back to blank if
     * {@code prefill} is {@code null}.
     */
    public void setPrefill(Result prefill) {
        if (prefill == null) {
            reset();
            return;
        }
        nameField.setText(prefill.name());
        commentField.setText(prefill.comment());
        typeComboBox.setSelectedItem(prefill.variableType());
        if (INPUT_TYPE.equals(prefill.variableType())) {
            setImportText(prefill.expression());
            defaultField.setText(prefill.defaultValue());
        } else {
            defaultField.setText("");
        }
        applyTypeVisibility();
    }

    /** Clears the form back to a blank "add new variable" state. */
    public void setDefineEnabled(boolean enabled) {
        importBtn.setEnabled(enabled);
    }

    public void focusName() {
        nameField.requestFocusInWindow();
    }

    public void reset() {
        nameField.setText("");
        commentField.setText("");
        setImportText("");
        defaultField.setText("");
        typeComboBox.setSelectedIndex(2);
        applyTypeVisibility();
    }

    /**
     * @return {@code true} if the form currently has enough input to submit:
     * Input Variable: a completed definition (an empty one would persist a row with no link back to the host's variable).
     * Other: non-empty name
     */
    public boolean hasValidInput() {
        if (nameField.getText().isEmpty()) {
            return false;
        }
        return !isInput() || !importField.getText().isEmpty();
    }

    /** @return the current field values, regardless of {@link #hasValidInput()}. */
    public Result getResult() {
        return new Result(nameField.getText(), commentField.getText(), (String) typeComboBox.getSelectedItem(),
                importField.getText(), isInput() ? defaultField.getText() : "");
    }

    public void setListener(AddVariablePanelListener listener) {
        this.listener = listener;
        applyTypeVisibility();
    }
}
