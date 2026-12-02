package ru.etu.mopis.configeditor.classes;

import java.awt.Component;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.math.BigDecimal;

import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;

import ru.etu.mopis.configeditor.draft.ParamDraft;
import ru.etu.mopis.type.ParamType;

/**
 * Диалог создания/редактирования параметра: id, название, тип, min, max, default.
 *
 * <p>Для строкового типа границы скрыты. Значение {@code default} задаётся чекбоксом:
 * снятый флажок означает «default отсутствует», установленный с пустым полем — явный
 * {@code null}. Тип при переопределении фиксируется вызывающим кодом.</p>
 */
public final class ParamEditorDialog {

    /**
     * Результат диалога.
     *
     * @param id         id параметра
     * @param title      название
     * @param type       тип
     * @param min        минимум (текст) или {@code null}
     * @param max        максимум (текст) или {@code null}
     * @param hasDefault задан ли default
     * @param defaultValue значение по умолчанию ({@code null} допустим)
     */
    public record ParamInput(String id,
                             String title,
                             ParamType type,
                             String min,
                             String max,
                             boolean hasDefault,
                             Object defaultValue) {

        /** Собрать изменяемый параметр черновика. */
        public ParamDraft toParam() {
            ParamDraft param = new ParamDraft(id, title, type.wireName());
            if (type.isNumeric()) {
                param.setMin(min);
                param.setMax(max);
            }
            if (hasDefault) {
                param.withDefault(coerceDefault(type, defaultValue));
            }
            return param;
        }

        private static Object coerceDefault(ParamType type, Object value) {
            if (value == null) {
                return null;
            }
            return switch (type) {
                case INTEGER -> value instanceof Number number
                        ? number.longValue() : Long.parseLong(String.valueOf(value).trim());
                case DECIMAL -> value instanceof BigDecimal decimal
                        ? decimal : new BigDecimal(String.valueOf(value).trim());
                case STRING -> String.valueOf(value);
            };
        }
    }

    private ParamEditorDialog() {
    }

    /** Создание нового параметра. */
    public static ParamInput showCreate(Component parent) {
        JTextField idField = new JTextField(16);
        JTextField titleField = new JTextField(20);
        JComboBox<String> typeCombo = new JComboBox<>(new String[]{
                ParamType.STRING.wireName(), ParamType.INTEGER.wireName(),
                ParamType.DECIMAL.wireName()});
        JTextField minField = new JTextField(10);
        JTextField maxField = new JTextField(10);
        JTextField defaultField = new JTextField(12);
        JCheckBox hasDefault = new JCheckBox("есть default");
        minField.setEnabled(false);
        maxField.setEnabled(false);
        typeCombo.addActionListener(event -> {
            boolean numeric = !ParamType.STRING.wireName()
                    .equals(typeCombo.getSelectedItem());
            minField.setEnabled(numeric);
            maxField.setEnabled(numeric);
        });

        if (!showDialog(parent, "Новый параметр", idField, titleField, typeCombo,
                minField, maxField, defaultField, hasDefault)) {
            return null;
        }
        ParamType type = ParamType.fromWire(String.valueOf(typeCombo.getSelectedItem()));
        return new ParamInput(idField.getText().trim(), titleField.getText().trim(), type,
                minField.getText(), maxField.getText(), hasDefault.isSelected(),
                hasDefault.isSelected() && !defaultField.getText().isBlank()
                        ? defaultField.getText().trim() : null);
    }

    /** Редактирование существующего/унаследованного параметра. */
    public static ParamInput showEdit(Component parent, ParamDraft param) {
        JTextField idField = new JTextField(param.getId(), 16);
        idField.setEditable(false);
        JTextField titleField = new JTextField(param.getTitle(), 20);
        JComboBox<String> typeCombo = new JComboBox<>(new String[]{
                ParamType.STRING.wireName(), ParamType.INTEGER.wireName(),
                ParamType.DECIMAL.wireName()});
        typeCombo.setSelectedItem(param.getType());
        JTextField minField = new JTextField(param.getMin() == null ? "" : param.getMin(), 10);
        JTextField maxField = new JTextField(param.getMax() == null ? "" : param.getMax(), 10);
        JTextField defaultField = new JTextField(
                param.getDefaultValue() == null ? "" : String.valueOf(param.getDefaultValue()), 12);
        JCheckBox hasDefault = new JCheckBox("есть default", param.isHasDefault());
        boolean numeric = param.resolvedType().map(ParamType::isNumeric).orElse(false);
        minField.setEnabled(numeric);
        maxField.setEnabled(numeric);

        if (!showDialog(parent, "Параметр", idField, titleField, typeCombo,
                minField, maxField, defaultField, hasDefault)) {
            return null;
        }
        ParamType type = ParamType.fromWire(String.valueOf(typeCombo.getSelectedItem()));
        return new ParamInput(param.getId(), titleField.getText().trim(), type,
                minField.getText(), maxField.getText(), hasDefault.isSelected(),
                hasDefault.isSelected() && !defaultField.getText().isBlank()
                        ? defaultField.getText().trim() : null);
    }

    private static boolean showDialog(Component parent, String title,
                                      JTextField idField, JTextField titleField,
                                      JComboBox<String> typeCombo, JTextField minField,
                                      JTextField maxField, JTextField defaultField,
                                      JCheckBox hasDefault) {
        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(2, 2, 2, 2);
        c.anchor = GridBagConstraints.WEST;
        addRow(panel, c, 0, "id:", idField);
        addRow(panel, c, 1, "название:", titleField);
        addRow(panel, c, 2, "тип:", typeCombo);
        addRow(panel, c, 3, "min:", minField);
        addRow(panel, c, 4, "max:", maxField);
        c.gridx = 0;
        c.gridy = 5;
        c.gridwidth = 2;
        panel.add(hasDefault, c);
        addRow(panel, c, 6, "default:", defaultField);
        int result = JOptionPane.showConfirmDialog(parent, panel, title,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        return result == JOptionPane.OK_OPTION;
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
