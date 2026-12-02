package expression.builder.view;

import java.awt.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import expression.builder.model.ExpressionEntry;
import usace.hec.expressions.DisplayNode;
import usace.hec.expressions.ExpressionNode;

public class ExpressionNodeTextBox extends JPanel {
    private final JTextArea textArea;
    private boolean isProgrammaticUpdate = false;
    private boolean infixSyntax = true;

    private TextUpdateListener textUpdateListener;

    public ExpressionNodeTextBox() {
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createTitledBorder("Expression Editor"));

        textArea = new JTextArea();
        textArea.setEditable(true);
        textArea.setFont(new Font("Monospaced", Font.PLAIN, 14));
        textArea.setLineWrap(true);
        textArea.setWrapStyleWord(true);
        textArea.setBorder(new EmptyBorder(8, 8, 8, 8));
        textArea.setText("");

        textArea.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { notifyUpdate(); }
            @Override public void removeUpdate(DocumentEvent e) { notifyUpdate(); }
            @Override public void changedUpdate(DocumentEvent e) { notifyUpdate(); }

            private void notifyUpdate() {
                if (!isProgrammaticUpdate && textUpdateListener != null) {
                    String text = textArea.getText().trim();
                    textUpdateListener.onTextUpdated(textArea.getText().trim());
                }
            }
        });

        add(new JScrollPane(textArea), BorderLayout.CENTER);
    }

    public void setNodeText(DisplayNode node) {
        isProgrammaticUpdate = true;
        String syntax = node != null ? node.defaultSyntax(false) : "";
        textArea.setText(syntax);
        textArea.setCaretPosition(0);
        isProgrammaticUpdate = false;
    }

    public void setExpressionNodeText(ExpressionNode node){
        textArea.setText(syntaxFor(node));
        textArea.setCaretPosition(0);
        if (textUpdateListener!=null){
            textUpdateListener.onTextUpdated(syntaxFor(node));
        }
    }

    public void insertNodeAtCursor(DisplayNode node) {
        if (node == null) return;
        String syntax;
        try {
            syntax = node.defaultSyntax(infixSyntax);
        } catch (Exception e) {
            syntax = node.displayName(false) + "()";
        }
        insertTextAtCursor(syntax);
        if (textUpdateListener!=null){
            textUpdateListener.onTextUpdated(textArea.getText().trim());
        }
    }

    public void insertExpressionAtCursor(ExpressionNode variable) {
        if (variable == null) return;
        insertTextAtCursor(syntaxFor(variable));
        if (textUpdateListener!=null){
            textUpdateListener.onTextUpdated(textArea.getText().trim());
        }
    }

    public void insertVariableAtCursor(ExpressionEntry e){
        if (e == null) return;
        String text = "[" + e.name() + "]";
        insertTextAtCursor(text);
        if (textUpdateListener!=null){
            textUpdateListener.onTextUpdated(textArea.getText().trim());
        }
    }

    private String syntaxFor(ExpressionNode node) {
        return infixSyntax ? node.ExcelSyntax() : node.PreFixSyntax();
    }

    /**
     * Inserts a raw syntax string at the cursor. Used as a fallback when
     * AST node instantiation fails, keeping the UI resilient.
     */
    public void insertTextAtCursor(String text) {
        if (text == null || text.isEmpty()) return;
        isProgrammaticUpdate = true;
        int caretPos = textArea.getCaretPosition();
        
        textArea.replaceRange(text, caretPos, caretPos);
        textArea.setCaretPosition(caretPos + text.length());
        textArea.requestFocusInWindow();
        isProgrammaticUpdate = false;
    }

    /**
     * Raw syntax string to replace textBox when editing a constant/default value of updatable variable.
     * @param text
     */
    public void setText(String text) {
        isProgrammaticUpdate = true;
        textArea.setText(text != null ? text : "");
        textArea.setCaretPosition(0);
        isProgrammaticUpdate = false;
        if (textUpdateListener != null) {
            textUpdateListener.onTextUpdated(textArea.getText());
        }
    }

    public int getCaretPosition() {
        return textArea.getCaretPosition();
    }

    /** Moves the cursor, clamped to the current text. */
    public void setCaretPosition(int position) {
        textArea.setCaretPosition(Math.max(0, Math.min(position, textArea.getText().length())));
    }

    public void setBorder(String borderName){
        setBorder(BorderFactory.createTitledBorder(borderName));
    }

    public String getExpression() {
        return textArea.getText();
    }

    public void setTextUpdateListener(TextUpdateListener listener) {
        this.textUpdateListener = listener;
    }

    public void setInfixSyntax(boolean infixSyntax){
        this.infixSyntax = infixSyntax;
    }
}