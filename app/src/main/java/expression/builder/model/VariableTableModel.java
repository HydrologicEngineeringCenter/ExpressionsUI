package expression.builder.model;

import javax.swing.table.AbstractTableModel;
import java.util.List;

public class VariableTableModel extends AbstractTableModel {
    private List<ExpressionEntry> data;

    public VariableTableModel(){};

    public VariableTableModel(List<ExpressionEntry> data){
        this.data = data;
    }

    private final String[] columns = {"Index", "Type", "Name", "Expression", "Default Value"};

    @Override
    public int getRowCount() {
        return data.size();
    }

    @Override
    public int getColumnCount() {
        return columns.length;
    }

    @Override
    public String getColumnName(int col) {
        return columns[col];
    }

    public void setData(List<ExpressionEntry> data){
        this.data = data;
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        ExpressionEntry d = data.get(rowIndex);
        return switch(columnIndex) {
            case 0 -> rowIndex;
            case 1 -> rowIndex == VariableTypes.outputIndex(data)
                    ? VariableTypeLabels.display(d.variableType()) + " (Output)"
                    : VariableTypeLabels.display(d.variableType());
            case 2 -> d.name();
            case 3 -> d.variableType().equals(VariableTypes.EXPRESSION_HOLDER) ? "Click to View" : d.expression();
            case 4 -> d.defaultValue();
            default -> null;
        };
    }

    @Override
    public boolean isCellEditable(int rowIndex, int columnIndex) {
        return super.isCellEditable(rowIndex, columnIndex);
    }
}