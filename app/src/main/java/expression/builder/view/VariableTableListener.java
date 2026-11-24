package expression.builder.view;

public interface VariableTableListener {
    public void getExpressionText(int row);
    public void rowDeleted(int row);
    void getTextComment(int row);
    void editRequested(int row);
    void rowMoved(int fromRow, int toRow);

    /**
     * A row was left-clicked (single or double). Inserting the row's variable into the expression is
     * done from the right-click menu instead, via {@link #getExpressionText}.
     */
    default void rowSelected(int row) {
    }
}
