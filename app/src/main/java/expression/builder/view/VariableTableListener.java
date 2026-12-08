package expression.builder.view;

public interface VariableTableListener {
    public void getExpressionText(int row);
    public void rowDeleted(int row);
    void getTextComment(int row);
    void rowMoved(int fromRow, int toRow);

    /** A first left-button press, before the table changes selection. */
    default void rowClickStarted() {
    }

    /**
     * The selected model row changed, or selection was cleared ({@code -1}).
     */
    default void rowSelected(int row) {
    }

    /** A row was double-clicked: insert its variable into the expression being edited. */
    default void rowDoubleClicked(int row) {
        getExpressionText(row);
    }
}
