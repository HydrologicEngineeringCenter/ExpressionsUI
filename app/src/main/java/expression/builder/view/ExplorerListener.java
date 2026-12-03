package expression.builder.view;

public interface ExplorerListener {


    record InputDefinition(String description, String suggestedName) {
    }

    String importUpdatable();
    void confirmUpdatableSaved(String name);
    void discardImport();
    void replace(String oldName, String name);
    void releaseUpdatable(String name);
    void changesMade();

    default InputDefinition defineInput(String editingName) {
        String name = importUpdatable();
        return name == null || name.isBlank() ? null : new InputDefinition(name, null);
    }

    default String describeInput(String name) {
        return null;
    }
}
