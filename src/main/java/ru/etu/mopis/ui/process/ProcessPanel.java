package ru.etu.mopis.ui.process;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;

import ru.etu.mopis.fsm.ActionPreview;
import ru.etu.mopis.ui.common.ErrorDialog;
import ru.etu.mopis.ui.common.UiText;

/**
 * Панель процесса: шаблон, текущее состояние, прогресс, действия, баннеры отказа/ошибки.
 */
public final class ProcessPanel extends JPanel implements ProcessView {

    private final JLabel titleLabel = new JLabel("Процесс не выбран");
    private final JLabel stateLabel = new JLabel(" ");
    private final JLabel reasonLabel = new JLabel(" ");
    private final JLabel bannerLabel = new JLabel(" ");
    private final JPanel statesPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
    private final ActionTableModel model = new ActionTableModel(this::stateTitle);
    private final JTable actionsTable = new JTable(model);
    private final JButton startButton = new JButton("Запустить процесс");
    private final JButton executeButton = new JButton("Выполнить");

    private ProcessViewState currentState;
    private Runnable startHandler = () -> { };
    private Consumer<String> executeHandler = actionId -> { };

    public ProcessPanel() {
        super(new BorderLayout(6, 6));
        setName("process.panel");
        setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));

        titleLabel.setName("process.title");
        stateLabel.setName("process.state");
        reasonLabel.setName("process.reason");
        reasonLabel.setForeground(new Color(0x70_50_00));
        bannerLabel.setName("process.banner");
        bannerLabel.setOpaque(true);
        bannerLabel.setVisible(false);
        bannerLabel.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));

        JPanel header = new JPanel(new GridLayout(0, 1, 2, 2));
        header.setBorder(BorderFactory.createTitledBorder("Процесс"));
        header.add(titleLabel);
        header.add(stateLabel);
        header.add(reasonLabel);
        header.add(bannerLabel);

        statesPanel.setName("process.states");
        statesPanel.setBorder(BorderFactory.createTitledBorder("Состояния"));
        JScrollPane statesScroll = new JScrollPane(statesPanel,
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        statesScroll.setPreferredSize(new java.awt.Dimension(100, 90));

        actionsTable.setName("process.actions");
        actionsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        actionsTable.setFillsViewportHeight(true);
        actionsTable.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                updateExecuteButton();
            }
        });

        startButton.setName("process.start");
        executeButton.setName("process.execute");
        executeButton.setEnabled(false);
        startButton.addActionListener(event -> startHandler.run());
        executeButton.addActionListener(event -> executeSelected());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        buttons.add(startButton);
        buttons.add(executeButton);

        JPanel center = new JPanel(new BorderLayout(4, 4));
        center.add(statesScroll, BorderLayout.NORTH);
        center.add(new JScrollPane(actionsTable), BorderLayout.CENTER);
        center.add(buttons, BorderLayout.SOUTH);

        add(header, BorderLayout.NORTH);
        add(center, BorderLayout.CENTER);
    }

    public void setStartHandler(Runnable startHandler) {
        this.startHandler = startHandler == null ? () -> { } : startHandler;
    }

    public void setExecuteHandler(Consumer<String> executeHandler) {
        this.executeHandler = executeHandler == null ? actionId -> { } : executeHandler;
    }

    private void executeSelected() {
        int row = actionsTable.getSelectedRow();
        if (row >= 0 && model.isExecutable(row)) {
            executeHandler.accept(model.previewAt(row).actionId());
        }
    }

    private void updateExecuteButton() {
        int row = actionsTable.getSelectedRow();
        executeButton.setEnabled(row >= 0 && model.isExecutable(row));
    }

    private String stateTitle(String stateId) {
        if (stateId == null) {
            return UiText.EMPTY;
        }
        if (currentState != null) {
            for (StateSummary summary : currentState.states()) {
                if (summary.id().equals(stateId)) {
                    return UiText.title(summary.title(), stateId);
                }
            }
        }
        return stateId;
    }

    @Override
    public void showProcess(ProcessViewState state, List<ActionPreview> actions) {
        this.currentState = state;
        model.setPreviews(actions);
        statesPanel.removeAll();
        if (state == null) {
            titleLabel.setText("Процесс не выбран");
            stateLabel.setText(" ");
            reasonLabel.setText(" ");
            startButton.setEnabled(false);
            executeButton.setEnabled(false);
            hideBanner();
            statesPanel.revalidate();
            statesPanel.repaint();
            return;
        }
        titleLabel.setText(UiText.title(state.processTitle(), state.processId())
                + (state.processId() == null ? "" : "  [" + state.processId() + "]"));
        stateLabel.setText(state.running()
                ? "Текущее состояние: " + UiText.title(state.stateTitle(), state.stateId())
                : "Процесс не запущен");
        reasonLabel.setText(state.startAllowed() ? " " : "Запуск недоступен: " + state.startReason());
        startButton.setEnabled(!state.running() && state.startAllowed());
        for (StateSummary summary : state.states()) {
            JLabel label = new JLabel(UiText.title(summary.title(), summary.id()));
            label.setOpaque(true);
            label.setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 6));
            if (summary.current()) {
                label.setBackground(new Color(0xC8_E6_C9));
                label.setForeground(new Color(0x1B_5E_20));
            } else if (summary.finalState()) {
                label.setBackground(new Color(0xE0_E0_E0));
            } else {
                label.setBackground(new Color(0xF5_F5_F5));
            }
            statesPanel.add(label);
        }
        actionsTable.clearSelection();
        updateExecuteButton();
        statesPanel.revalidate();
        statesPanel.repaint();
    }

    @Override
    public void showProcessStatus(String message) {
        showBanner(message, new Color(0xE8_F5_E9), new Color(0x1B_5E_20));
    }

    @Override
    public void showProcessRejected(String reason) {
        showBanner("Отказ: " + UiText.orDash(reason), new Color(0xFF_F4_CE), new Color(0x7A_5B_00));
    }

    @Override
    public void showProcessError(String title, String message) {
        showBanner("Ошибка: " + UiText.orDash(message), new Color(0xFF_CD_D2), new Color(0x8B_00_0F));
        ErrorDialog.show(this, title, message);
    }

    private void showBanner(String text, Color background, Color foreground) {
        bannerLabel.setText(text);
        bannerLabel.setBackground(background);
        bannerLabel.setForeground(foreground);
        bannerLabel.setVisible(true);
    }

    private void hideBanner() {
        bannerLabel.setText(" ");
        bannerLabel.setVisible(false);
    }

    public ActionTableModel model() {
        return model;
    }

    public JTable table() {
        return actionsTable;
    }

    public JButton startButton() {
        return startButton;
    }

    public JButton executeButton() {
        return executeButton;
    }
}
