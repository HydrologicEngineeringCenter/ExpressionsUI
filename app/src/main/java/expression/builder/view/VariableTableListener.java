package expression.builder.view;

public interface VariableTableListener {
    public void getExpressionText(int row);
    public void rowDeleted(int row);
    void getTextComment(int row);
    void editRequested(int row);
    void rowMoved(int fromRow, int toRow);

    /**
     * A row was single-clicked. A double-click also starts with this call, followed by {@link #rowDoubleClicked}.
     */
    default void rowSelected(int row) {
    }

    /** A row was double-clicked: insert its variable into the expression being edited. */
    default void rowDoubleClicked(int row) {
        getExpressionText(row);
    }
}
