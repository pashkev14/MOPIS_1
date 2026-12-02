package ru.etu.mopis.configeditor.process;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;

import ru.etu.mopis.configeditor.common.StringTableModel;
import ru.etu.mopis.configeditor.draft.ProcessDraft;
import ru.etu.mopis.configeditor.draft.TransitionDraft;

/**
 * Диалог редактора ДНФ перехода: дизъюнкты, предикаты с {@code not} и предпросмотр.
 */
public final class TransitionDnfDialog {

    private TransitionDnfDialog() {
    }

    /** Показать модальный редактор условия. */
    public static void show(java.awt.Component parent, ProcessDraft process,
                            TransitionDraft transition, Runnable onChange) {
        DnfPanel panel = new DnfPanel(process, transition, onChange);
        int result = JOptionPane.showConfirmDialog(parent, panel, "Условие перехода (ДНФ)",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) {
            return;
        }
        panel.commit();
    }

    /** Панель редактора; используется и диалогом, и smoke-тестами. */
    public static final class DnfPanel extends JPanel implements TransitionDnfEditorPresenter.View {

        private final TransitionDnfEditorPresenter presenter;
        private final StringTableModel clauseModel = new StringTableModel("дизъюнкт");
        private final JTable clauseTable = new JTable(clauseModel);
        private final StringTableModel refModel = new StringTableModel("предикат", "НЕ");
        private final JTable refTable = new JTable(refModel);
        private final JComboBox<String> predicateCombo = new JComboBox<>();
        private final JLabel previewLabel = new JLabel(" ");

        DnfPanel(ProcessDraft process, TransitionDraft transition, Runnable onChange) {
            super(new BorderLayout(6, 6));
            setName("editor.dnf");
            this.presenter = new TransitionDnfEditorPresenter(process, transition, this, onChange);
            buildUi();
            presenter.refresh();
        }

        private void buildUi() {
            clauseTable.setName("dnf.clauses");
            clauseTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            clauseTable.getSelectionModel().addListSelectionListener(event -> {
                if (!event.getValueIsAdjusting() && clauseTable.getSelectedRow() >= 0) {
                    presenter.selectClause(clauseTable.getSelectedRow());
                }
            });

            JPanel left = new JPanel(new BorderLayout(4, 4));
            left.setBorder(BorderFactory.createTitledBorder("Дизъюнкты (ИЛИ)"));
            left.add(new JScrollPane(clauseTable), BorderLayout.CENTER);
            JPanel clauseButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
            clauseButtons.add(button("Добавить дизъюнкт", "dnf.addClause", presenter::addClause));
            clauseButtons.add(button("Удалить", "dnf.removeClause", () ->
                    presenter.removeClause(clauseTable.getSelectedRow())));
            left.add(clauseButtons, BorderLayout.SOUTH);

            refTable.setName("dnf.refs");
            JPanel right = new JPanel(new BorderLayout(4, 4));
            right.setBorder(BorderFactory.createTitledBorder("Предикаты дизъюнкта (И)"));
            right.add(new JScrollPane(refTable), BorderLayout.CENTER);
            JPanel refButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
            predicateCombo.setName("dnf.predicate");
            presenter.predicateChoices().keySet().forEach(predicateCombo::addItem);
            refButtons.add(predicateCombo);
            refButtons.add(button("Добавить предикат", "dnf.addRef", () -> {
                int clause = clauseTable.getSelectedRow();
                Object selected = predicateCombo.getSelectedItem();
                presenter.addRef(clause, selected == null ? null : String.valueOf(selected), false);
            }));
            refButtons.add(button("НЕ", "dnf.toggle", () -> presenter.toggleNegation(
                    clauseTable.getSelectedRow(), refTable.getSelectedRow())));
            refButtons.add(button("Удалить", "dnf.removeRef", () -> presenter.removeRef(
                    clauseTable.getSelectedRow(), refTable.getSelectedRow())));
            right.add(refButtons, BorderLayout.SOUTH);

            JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, right);
            split.setResizeWeight(0.4);
            add(split, BorderLayout.CENTER);
            previewLabel.setName("dnf.preview");
            add(previewLabel, BorderLayout.SOUTH);
        }

        private static JButton button(String title, String name, Runnable action) {
            JButton button = new JButton(title);
            button.setName(name);
            button.addActionListener(event -> action.run());
            return button;
        }

        /** Применить условие к переходу (вызывается по OK). */
        public void commit() {
            // Изменения уже внесены в TransitionDraft презентером.
        }

        public TransitionDnfEditorPresenter presenter() {
            return presenter;
        }

        @Override
        public void showClauses(List<TransitionDnfEditorPresenter.ClauseRow> clauses) {
            List<List<String>> data = clauses.stream()
                    .map(row -> List.of(row.text())).toList();
            clauseModel.setData(data);
        }

        @Override
        public void showRefs(int clauseIndex, List<TransitionDnfEditorPresenter.RefRow> refs) {
            List<List<String>> data = refs.stream()
                    .map(row -> List.of(row.predicateId(), row.negated() ? "да" : ""))
                    .toList();
            refModel.setData(data);
        }

        @Override
        public void showPreview(String preview) {
            previewLabel.setText("Условие: " + preview);
        }

        @Override
        public void showError(String message) {
            previewLabel.setText("Ошибка: " + message);
        }
    }
}
