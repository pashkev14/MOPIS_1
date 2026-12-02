package ru.etu.mopis.configeditor.process;

import java.awt.Component;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.List;
import java.util.Map;

import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;

import ru.etu.mopis.configeditor.draft.TransitionDraft;

/**
 * Диалог нового перехода: исходное состояние, действие и целевое состояние.
 * Условие задаётся отдельным редактором ДНФ.
 */
public final class TransitionDialog {

    /**
     * Результат диалога.
     */
    public record TransitionInput(String from, String action, String target) {

        public TransitionDraft toTransition() {
            return new TransitionDraft(from, action, target);
        }
    }

    private TransitionDialog() {
    }

    public static TransitionInput show(Component parent, Map<String, String> stateTitles,
                                       List<ProcessEditorPresenter.ActionRow> actions) {
        JComboBox<String> fromCombo = new JComboBox<>(stateTitles.keySet().toArray(String[]::new));
        JComboBox<String> actionCombo = new JComboBox<>(
                actions.stream().map(ProcessEditorPresenter.ActionRow::id).toArray(String[]::new));
        JComboBox<String> toCombo = new JComboBox<>(stateTitles.keySet().toArray(String[]::new));

        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(2, 2, 2, 2);
        c.anchor = GridBagConstraints.WEST;
        addRow(panel, c, 0, "из:", fromCombo);
        addRow(panel, c, 1, "действие:", actionCombo);
        addRow(panel, c, 2, "в:", toCombo);

        int result = JOptionPane.showConfirmDialog(parent, panel, "Переход",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) {
            return null;
        }
        return new TransitionInput(String.valueOf(fromCombo.getSelectedItem()),
                String.valueOf(actionCombo.getSelectedItem()),
                String.valueOf(toCombo.getSelectedItem()));
    }

    private static void addRow(JPanel panel, GridBagConstraints c, int row,
                               String label, Component field) {
        c.gridx = 0;
        c.gridy = row;
        c.gridwidth = 1;
        panel.add(new JLabel(label), c);
        c.gridx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        panel.add(field, c);
    }
}
