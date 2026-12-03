package expression.builder.model;

/**
 * Maps the variable type stored in an {@link ExpressionEntry} to the label shown to users
 */
public final class VariableTypeLabels {

    private VariableTypeLabels() {
        throw new AssertionError("Utility class, don't instantiate");
    }

    public static String display(Object variableType) {
        String retVal = "";
        if (variableType != null) {
            retVal = "Updatable Variable".equals(variableType) ? "Input Variable" : variableType.toString();
        }
        return retVal;
    }
}
