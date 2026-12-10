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
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.function.IntFunction;

public class VariableTableView extends JPanel {
    private static final Color INVALID_ROW_COLOR = new Color(255, 205, 205);
    //width of the "..." button at the right edge of a Value cell
    private static final int VALUE_BUTTON_WIDTH = 24;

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
    //Model rows whose edits haven't been saved yet
    private Set<Integer> modifiedRows = Set.of();
    //A row's comment as edited but not saved, or null if the row has no unsaved edits
    private IntFunction<String> editedComment = row -> null;
    //True from a press on a Value cell's "..." button until its click, so the table ignores that press
    private boolean valueButtonPressed;
    private JDialog valueDialog;
    private JTextArea valueText;

    public VariableTableView(){
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createTitledBorder("Variable Table"));
        setMinimumSize(new Dimension(400, 200));
        model = new VariableTableModel();
        table = new JTable(model) {
            @Override
            protected void processMouseEvent(MouseEvent e) {
                //"...": show the value without selecting the row, so the row being edited stays loaded
                if (e.getID() == MouseEvent.MOUSE_PRESSED) {
                    valueButtonPressed = SwingUtilities.isLeftMouseButton(e) && onValueButton(e.getPoint());
                    if (valueButtonPressed) {
                        showValue(modelRowAt(e), getCellRect(rowAtPoint(e.getPoint()), columnAtPoint(e.getPoint()), false));
                        return;
                    }
                } else if (valueButtonPressed && (e.getID() == MouseEvent.MOUSE_RELEASED || e.getID() == MouseEvent.MOUSE_CLICKED)) {
                    valueButtonPressed = e.getID() == MouseEvent.MOUSE_RELEASED;
                    return;
                }
                if (listener != null && e.getID() == MouseEvent.MOUSE_PRESSED
                        && SwingUtilities.isLeftMouseButton(e) && e.getClickCount() == 1) {
                    listener.rowClickStarted();
                }
                super.processMouseEvent(e);
            }

            @Override
            protected void processMouseMotionEvent(MouseEvent e) {
                if (!(valueButtonPressed && e.getID() == MouseEvent.MOUSE_DRAGGED)) {
                    super.processMouseMotionEvent(e);
                }
            }

            //The row's comment, if it has one
            @Override
            public String getToolTipText(MouseEvent e) {
                if (onValueButton(e.getPoint())) {
                    return "Show the full value";
                }
                int row = modelRowAt(e);
                if (row < 0) {
                    return null;
                }
                String saved = blankToEmpty(model.getEntry(row).comment());
                String edited = editedComment.apply(row);
                boolean modified = edited != null || modifiedRows.contains(row);
                edited = blankToEmpty(edited);
                StringBuilder tip = new StringBuilder();
                if (modified && !edited.equals(saved)) {
                    //the comment itself was edited: show the new one, then the saved one
                    tip.append(edited.isEmpty() ? "<i>Comment removed</i>" : "<b>" + toHtml(edited) + "</b> <i>(edited)</i>");
                    tip.append("<br>Saved: ").append(saved.isEmpty() ? "<i>none</i>" : toHtml(saved));
                } else if (!saved.isEmpty()) {
                    tip.append(toHtml(saved));
                }
                if (modified) {
                    tip.append(tip.length() > 0 ? "<br><br>" : "").append("<i>Unsaved changes. Click Save to keep them.</i>");
                }
                return tip.length() == 0 ? null : "<html>" + tip + "</html>";
            }
        };
        popup = new JPopupMenu();

        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setDragEnabled(true);
        table.setDropMode(DropMode.INSERT_ROWS);
        table.setTransferHandler(new RowReorderHandler());
        table.setDefaultRenderer(Object.class, new InvalidRowRenderer());
        table.getColumnModel().getColumn(VariableTableModel.VALUE_COLUMN).setCellRenderer(new ValueRenderer());

        table.getColumnModel().getColumn(0).setPreferredWidth(55);
        table.getColumnModel().getColumn(1).setPreferredWidth(100);
        table.getColumnModel().getColumn(2).setPreferredWidth(120);
        table.getColumnModel().getColumn(3).setPreferredWidth(160);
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
        }
    }

    private boolean onValueButton(Point p) {
        int viewRow = table.rowAtPoint(p);
        int viewColumn = table.columnAtPoint(p);
        if (viewRow < 0 || viewColumn < 0 || table.convertColumnIndexToModel(viewColumn) != VariableTableModel.VALUE_COLUMN) {
            return false;
        }
        Object value = table.getValueAt(viewRow, viewColumn);
        if (value == null || value.toString().isEmpty()) {
            return false;
        }
        Rectangle cell = table.getCellRect(viewRow, viewColumn, false);
        return p.x >= cell.x + cell.width - VALUE_BUTTON_WIDTH;
    }

    //A small window with the row's whole value, for values too long for the cell. Reused for each row.
    private void showValue(int modelRow, Rectangle cell) {
        ExpressionEntry entry = model.getEntry(modelRow);
        if (valueDialog == null) {
            valueDialog = new JDialog(SwingUtilities.getWindowAncestor(this), Dialog.ModalityType.MODELESS);
            valueText = new JTextArea(6, 40);
            valueText.setEditable(false);
            valueText.setLineWrap(true);
            valueText.setWrapStyleWord(true);
            valueText.setFont(new Font("Monospaced", Font.PLAIN, 13));
            valueText.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
            JButton close = new JButton("Close");
            close.addActionListener(e -> valueDialog.setVisible(false));
            JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
            buttons.add(close);
            JPanel content = new JPanel(new BorderLayout());
            content.add(new JScrollPane(valueText), BorderLayout.CENTER);
            content.add(buttons, BorderLayout.SOUTH);
            valueDialog.setContentPane(content);
            valueDialog.getRootPane().registerKeyboardAction(e -> valueDialog.setVisible(false),
                    KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
            valueDialog.pack();
        }
        valueDialog.setTitle(entry.name() + " Value");
        valueText.setText(entry.expression());
        valueText.setCaretPosition(0);
        if (!valueDialog.isVisible()) {
            Point below = new Point(cell.x, cell.y + cell.height);
            SwingUtilities.convertPointToScreen(below, table);
            valueDialog.setLocation(below);
        }
        valueDialog.setVisible(true);
    }

    private static String blankToEmpty(String text) {
        return text == null || text.isBlank() ? "" : text.strip();
    }

    private static String toHtml(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>");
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

    //Model-row indices with edits that haven't been saved: their names show a trailing "*".
    //Supplies a row's edited comment for its tooltip: null if the row has no unsaved edits.
    void setEditedComment(IntFunction<String> editedComment) {
        this.editedComment = editedComment;
    }

    void setModifiedRows(Set<Integer> modifiedRows) {
        this.modifiedRows = modifiedRows;
        table.repaint();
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
            int modelRow = table.convertRowIndexToModel(row);
            if (!isSelected) {
                c.setBackground(invalidRows.contains(modelRow) ? INVALID_ROW_COLOR : table.getBackground());
            }
            if (table.convertColumnIndexToModel(column) == VariableTableModel.NAME_COLUMN && modifiedRows.contains(modelRow)) {
                setText(value + " *");
                setFont(getFont().deriveFont(Font.ITALIC));
            }
            return c;
        }
    }

    //Value cells: the value, with a "..." button at the right edge that opens the whole value.
    private class ValueRenderer implements javax.swing.table.TableCellRenderer {
        private final InvalidRowRenderer text = new InvalidRowRenderer();
        private final JButton button = new JButton("...");
        private final JPanel panel = new JPanel(new BorderLayout());

        ValueRenderer() {
            button.setMargin(new Insets(0, 0, 0, 0));
            button.setFocusable(false);
            button.setPreferredSize(new Dimension(VALUE_BUTTON_WIDTH, 1));
            panel.add(button, BorderLayout.EAST);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                       boolean hasFocus, int row, int column) {
            Component c = text.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            if (value == null || value.toString().isEmpty()) {
                return c;
            }
            panel.add(c, BorderLayout.CENTER);
            panel.setBackground(c.getBackground());
            return panel;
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
