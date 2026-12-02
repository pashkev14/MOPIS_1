package ru.etu.mopis.configeditor.process;

import java.awt.Component;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.List;
import java.util.Set;

import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;

import ru.etu.mopis.configeditor.draft.PredicateDraft;

/**
 * Диалог предиката: id, переключатель «параметр / класс», оператор и значение.
 * Поле значения скрывается для {@code filled}/{@code in_range}; {@code aggregate}
 * и пути с точкой не предлагаются.
 */
public final class PredicateDialog {

    private static final List<String> OPERATORS =
            List.of("filled", "in_range", "=", "!=", "<", "<=", ">", ">=");

    /**
     * Результат диалога.
     */
    public record PredicateInput(String id,
                                 String parameter,
                                 String classId,
                                 String operator,
                                 String value) {

        /** Собрать изменяемый предикат черновика. */
        public PredicateDraft toPredicate() {
            PredicateDraft predicate = new PredicateDraft(id);
            if (parameter != null && !parameter.isBlank()) {
                predicate.setParameter(parameter);
            } else if (classId != null && !classId.isBlank()) {
                predicate.setClassId(classId);
            }
            predicate.setOperator(operator);
            if (PredicateDraft.isBinaryOperator(operator)) {
                predicate.setValue(value == null || value.isBlank() ? "" : value.trim());
            }
            return predicate;
        }
    }

    private PredicateDialog() {
    }

    /** Диалог нового предиката. */
    public static PredicateInput show(Component parent, List<String> parameters,
                                      List<String> classes, Set<String> roles) {
        JTextField idField = new JTextField(16);
        JComboBox<String> kindCombo = new JComboBox<>(new String[]{"параметр", "класс"});
        JComboBox<String> sourceCombo = new JComboBox<>(parameters.toArray(String[]::new));
        JComboBox<String> classCombo = new JComboBox<>(classes.toArray(String[]::new));
        JComboBox<String> operatorCombo = new JComboBox<>(OPERATORS.toArray(String[]::new));
        JTextField valueField = new JTextField(12);

        classCombo.setEnabled(false);

        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(2, 2, 2, 2);
        c.anchor = GridBagConstraints.WEST;
        addRow(panel, c, 0, "id:", idField);
        addRow(panel, c, 1, "источник:", kindCombo);
        addRow(panel, c, 2, "параметр:", sourceCombo);
        addRow(panel, c, 3, "класс:", classCombo);
        addRow(panel, c, 4, "оператор:", operatorCombo);
        addRow(panel, c, 5, "значение:", valueField);

        int result = JOptionPane.showConfirmDialog(parent, panel, "Предикат",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) {
            return null;
        }
        boolean parameterKind = kindCombo.getSelectedIndex() == 0;
        return new PredicateInput(idField.getText().trim(),
                parameterKind ? String.valueOf(sourceCombo.getSelectedItem()) : null,
                parameterKind ? null : String.valueOf(classCombo.getSelectedItem()),
                String.valueOf(operatorCombo.getSelectedItem()),
                valueField.getText());
    }

    private static void addRow(JPanel panel, GridBagConstraints c, int row,
                               String label, Component field) {
        c.gridx = 0;
        c.gridy = row;
        c.gridwidth = 1;
        c.fill = GridBagConstraints.NONE;
        panel.add(new JLabel(label), c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        panel.add(field, c);
    }
}
