package expression.builder.view;

import expression.builder.model.ExpressionEntry;
import expression.builder.model.VariableTableModel;

import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.util.List;
import java.util.Set;

public class VariableTableView extends JPanel {
    private static final Color INVALID_ROW_COLOR = new Color(255, 205, 205);

    private JTable table;
    private final VariableTableModel model;
    private TableRowSorter<VariableTableModel> sorter;
    private TableSearchBar searchBar;
    private JPopupMenu popup;
    private VariableTableListener listener;
    private boolean dataSet = false;
    private Set<Integer> invalidRows = Set.of();
    private int popupRow = -1;
    private boolean restoringSelection;

    public VariableTableView(){
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createTitledBorder("Variable Table"));
        setMinimumSize(new Dimension(400, 200));
        model = new VariableTableModel();
        table = new JTable(model) {
            @Override
            protected void processMouseEvent(MouseEvent e) {
                if (listener != null && e.getID() == MouseEvent.MOUSE_PRESSED
                        && SwingUtilities.isLeftMouseButton(e) && e.getClickCount() == 1) {
                    listener.rowClickStarted();
                }
                super.processMouseEvent(e);
            }
        };
        popup = new JPopupMenu();

        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setDragEnabled(true);
        table.setDropMode(DropMode.INSERT_ROWS);
        table.setTransferHandler(new RowReorderHandler());
        table.setDefaultRenderer(Object.class, new InvalidRowRenderer());

        table.getColumnModel().getColumn(0).setPreferredWidth(55);
        table.getColumnModel().getColumn(1).setPreferredWidth(100);
        table.getColumnModel().getColumn(2).setPreferredWidth(120);
        table.getColumnModel().getColumn(3).setPreferredWidth(100);
        table.getColumnModel().getColumn(4).setPreferredWidth(120);

        JMenuItem removeItem = new JMenuItem("Remove row");
        JMenuItem insertItem = new JMenuItem("Insert into expression");
        JMenuItem moveUpItem = new JMenuItem("Move up");
        JMenuItem moveDownItem = new JMenuItem("Move down");
        popup.add(removeItem);
        popup.add(insertItem);
        popup.addSeparator();
        popup.add(moveUpItem);
        popup.add(moveDownItem);
        removeItem.addActionListener(e -> {
            if (listener != null) {
                listener.rowDeleted(popupRow);
            }
        });
        insertItem.addActionListener(e -> {
            if (listener != null) {
                listener.getExpressionText(popupRow);
            }
        });
        moveUpItem.addActionListener(e -> movePopupRow(-1));
        moveDownItem.addActionListener(e -> movePopupRow(1));

        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting() && !restoringSelection) {
                notifySelection();
            }
        });

        //first click and hold allows for row dragging
        table.addMouseMotionListener(new MouseAdapter() {
            @Override
            public void mouseDragged(MouseEvent e) {
                if (!orderChanged() && table.getSelectedRow() >= 0) {
                    table.getTransferHandler().exportAsDrag(table, e, TransferHandler.MOVE);
                }
            }
        });

        // Context actions target the clicked row without changing the expression being edited.
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                int row = modelRowAt(e);
                if (SwingUtilities.isRightMouseButton(e) && row >= 0) {
                    popupRow = row;
                    moveUpItem.setEnabled(canMovePopupRow(-1));
                    moveDownItem.setEnabled(canMovePopupRow(1));
                    popup.show(table, e.getX(), e.getY());
                } else if (SwingUtilities.isLeftMouseButton(e) && row < 0) {
                    clearSelection();
                }
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                int row = modelRowAt(e);
                if (SwingUtilities.isLeftMouseButton(e) && e.getClickCount() == 2 && row >= 0 && listener != null) {
                    listener.rowDoubleClicked(row);
                }
            }
        });

        add(new JScrollPane(table), BorderLayout.CENTER);
    }

    private int modelRowAt(MouseEvent e) {
        int viewRow = table.rowAtPoint(e.getPoint());
        return viewRow < 0 ? -1 : table.convertRowIndexToModel(viewRow);
    }

    private boolean canMovePopupRow(int direction) {
        int destination = popupRow + direction;
        int rowCount = model.getRowCount();
        return !orderChanged() && popupRow >= 0 && popupRow < rowCount
                && destination >= 0 && destination < rowCount;
    }

    private void movePopupRow(int direction) {
        if (listener != null && canMovePopupRow(direction)) {
            // A downward move inserts after the next row in the pre-move list.
            int insertionRow = direction < 0 ? popupRow - 1 : popupRow + 2;
            listener.rowMoved(popupRow, insertionRow);
        }
    }

    public int getSelectedRow() {
        int viewRow = table.getSelectedRow();
        return viewRow < 0 ? -1 : table.convertRowIndexToModel(viewRow);
    }

    private void notifySelection() {
        if (listener != null) {
            listener.rowSelected(getSelectedRow());
            int row = getSelectedRow();
            if (row >= 0) {
                listener.getTextComment(row);
            }
        }
    }

    public void setVariableTableListener(VariableTableListener listener){
        this.listener = listener;
    }
    public void refresh(){
        model.fireTableDataChanged();
    }

    void refreshKeepingSelection(int modelRow) {
        // The table refresh clears selection before the row's new view index is available.
        restoringSelection = true;
        try {
            refresh();
            revealRow(modelRow);
            selectRow(modelRow);
        } finally {
            restoringSelection = false;
        }
        notifySelection();
    }

    /** Selects the row at the given model index and scrolls it into view (no-op if it's filtered out). */
    public void selectRow(int modelRow) {
        if (modelRow < 0 || modelRow >= model.getRowCount()) {
            return;
        }
        int viewRow = table.convertRowIndexToView(modelRow);
        if (viewRow < 0) {
            return;
        }
        table.getSelectionModel().setSelectionInterval(viewRow, viewRow);
        table.scrollRectToVisible(table.getCellRect(viewRow, 0, true));
    }

    public void clearSelection() {
        table.clearSelection();
    }

    void revealRow(int modelRow) {
        if (modelRow >= 0 && table.convertRowIndexToView(modelRow) < 0) {
            searchBar.clearFilter();
        }
    }

    //Model-row indices whose expression references a variable not defined by an earlier row.
    public void setInvalidRows(Set<Integer> invalidRows) {
        this.invalidRows = invalidRows;
    }

    public VariableTableModel getModel(){
        return this.model;
    }

    public void setData(List<ExpressionEntry> data) {
        model.setData(data);
        createTableRowSorter();
        dataSet = true;
    }
    public void createTableRowSorter() {
        if (!dataSet) {
            sorter = new TableRowSorter<>(model);
            table.setRowSorter(sorter);
            searchBar = new TableSearchBar("ExpressionNode Explorer", "Filter by name, operator, or category...", sorter);
            add(searchBar, BorderLayout.NORTH);
        }
    }

    //True while the search bar filters rows or a column header sorts them: view rows then aren't model rows
    private boolean orderChanged() {
        return sorter != null && (sorter.getRowFilter() != null || !sorter.getSortKeys().isEmpty());
    }

    private class InvalidRowRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            if (!isSelected) {
                int modelRow = table.convertRowIndexToModel(row);
                c.setBackground(invalidRows.contains(modelRow) ? INVALID_ROW_COLOR : table.getBackground());
            }
            return c;
        }
    }

    //ROW DRAGGING LOGIC BELOW, NOT NECESSARY TO UNDERSTAND (Swing library takes care of things)


    /**
     * Row reordering is only enabled while the search bar's filter and column sorting are inactive — otherwise the
     * view's row order no longer matches the model's, so a drop location wouldn't mean what it looks like.
     */
    private class RowReorderHandler extends TransferHandler {
        private static final DataFlavor ROW_INDEX_FLAVOR = new DataFlavor(Integer.class, "Row index");

        @Override
        public int getSourceActions(JComponent c) {
            return orderChanged() ? TransferHandler.NONE : TransferHandler.MOVE;
        }

        @Override
        protected Transferable createTransferable(JComponent c) {
            int selectedRow = table.getSelectedRow();
            return selectedRow < 0 ? null : new RowIndexTransferable(selectedRow);
        }

        @Override
        public boolean canImport(TransferSupport support) {
            return !orderChanged() && support.isDrop() && support.isDataFlavorSupported(ROW_INDEX_FLAVOR);
        }

        @Override
        public boolean importData(TransferSupport support) {
            if (!canImport(support)) return false;
            try {
                int fromRow = (int) support.getTransferable().getTransferData(ROW_INDEX_FLAVOR);
                int toRow = Math.min(((JTable.DropLocation) support.getDropLocation()).getRow(), table.getRowCount());
                if (listener != null) listener.rowMoved(fromRow, toRow);
                return true;
            } catch (UnsupportedFlavorException | IOException e) {
                return false;
            }
        }
    }

    private static class RowIndexTransferable implements Transferable {
        private final Integer rowIndex;

        RowIndexTransferable(int rowIndex) {
            this.rowIndex = rowIndex;
        }

        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[]{RowReorderHandler.ROW_INDEX_FLAVOR};
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return RowReorderHandler.ROW_INDEX_FLAVOR.equals(flavor);
        }

        @Override
        public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
            if (!isDataFlavorSupported(flavor)) throw new UnsupportedFlavorException(flavor);
            return rowIndex;
        }
    }
}
