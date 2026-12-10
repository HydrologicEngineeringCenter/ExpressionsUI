package expression.builder.model;

import java.util.List;

/**
 * The variable types stored in an {@link ExpressionEntry}, and which row is the output.
 */
public final class VariableTypes {

    public static final String CONSTANT = "Constant";
    /** Shown to users as "Input Variable" (see {@link VariableTypeLabels}). */
    public static final String UPDATABLE = "Updatable Variable";
    public static final String EXPRESSION_HOLDER = "Expression Holder";
    /** Saved before the output became the last Expression Holder; treated as an Expression Holder. */
    public static final String LEGACY_FINAL_OUTPUT = "Final Output";

    private VariableTypes() {
        throw new AssertionError("Utility class, don't instantiate");
    }

    public static boolean isExpressionHolder(String variableType) {
        return EXPRESSION_HOLDER.equals(variableType) || LEGACY_FINAL_OUTPUT.equals(variableType);
    }

    /**
     * @return the index of the row whose value is the result: the last Expression Holder, or -1 if there is none
     */
    public static int outputIndex(List<ExpressionEntry> entries) {
        if (entries != null) {
            for (int i = entries.size() - 1; i >= 0; i--) {
                if (isExpressionHolder(entries.get(i).variableType())) {
                    return i;
                }
            }
        }
        return -1;
    }
}
