package expression.builder.view;

public interface AddVariablePanelListener {
    ExplorerListener.InputDefinition importRequested();
    void discardImport();
    void hideScript(boolean hidden);
    void showEditor(boolean visible);
    void defaultValueChanged(String text);
    void constantBorder();
    void expressionBorder();
}
