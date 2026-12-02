package ru.etu.mopis.ui.objects;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListCellRenderer;
import javax.swing.DefaultListCellRenderer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import ru.etu.mopis.service.ObjectValidationException;
import ru.etu.mopis.type.Obj;
import ru.etu.mopis.type.ObjectClass;
import ru.etu.mopis.ui.AppContext;

/**
 * Диалог создания/изменения объекта. Поля строятся по действующим параметрам класса;
 * логика — в {@link ObjectEditorPresenter}. Диалог только собирает ввод и показывает ошибки.
 */
public final class ObjectEditorDialog extends JDialog {

    private final AppContext context;
    private final ObjectEditorPresenter presenter;
    private final Consumer<Obj> onSaved;

    private final JTextField idField = new JTextField(20);
    private final JComboBox<ObjectClass> classBox = new JComboBox<>();
    private final JPanel fieldsPanel = new JPanel(new GridBagLayout());
    private final JLabel errorLabel = new JLabel(" ");
    private final JLabel warningLabel = new JLabel(" ");
    private final JButton saveButton = new JButton("Сохранить");
    private final JButton cancelButton = new JButton("Отмена");

    private final Map<String, JTextField> valueFields = new LinkedHashMap<>();
    private final Map<String, JCheckBox> nullBoxes = new LinkedHashMap<>();
    private final Map<String, JLabel> warnings = new LinkedHashMap<>();

    private boolean updating;
    private Obj saved;
    private boolean classInitialized;

    /**
     * @param existingId id существующего объекта или {@code null} для создания
     * @param initialClassId начальный класс при создании (может быть {@code null})
     */
    public ObjectEditorDialog(Window owner, AppContext context, String existingId,
                              String initialClassId, Consumer<Obj> onSaved) {
        super(owner, existingId == null ? "Новый объект" : "Объект " + existingId,
                ModalityType.APPLICATION_MODAL);
        this.context = context;
        this.onSaved = onSaved;
        this.presenter = new ObjectEditorPresenter(context.objects(), context.model().classes());
        if (existingId == null) {
            presenter.startCreate(initialClassId);
        } else {
            presenter.startEdit(existingId);
        }
        buildUi();
        installClassChoices();
        rebuildFields();
        setLocationRelativeTo(owner);
    }

    private void buildUi() {
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        JPanel top = new JPanel(new GridBagLayout());
        top.setBorder(BorderFactory.createEmptyBorder(12, 16, 4, 16));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 4, 4, 4);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1;

        gbc.gridx = 0;
        gbc.gridy = 0;
        top.add(new JLabel("ID:"), gbc);
        gbc.gridx = 1;
        idField.setName("object.id");
        idField.getAccessibleContext().setAccessibleName("Идентификатор объекта");
        top.add(idField, gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        top.add(new JLabel("Класс:"), gbc);
        gbc.gridx = 1;
        classBox.setName("object.class");
        classBox.getAccessibleContext().setAccessibleName("Класс объекта");
        classBox.setRenderer(classRenderer());
        classBox.addActionListener(event -> {
            if (!classInitialized) {
                return;
            }
            Object selected = classBox.getSelectedItem();
            if (selected instanceof ObjectClass objectClass && !presenter.isEditMode()) {
                presenter.startCreate(objectClass.id());
                rebuildFields();
            }
        });
        top.add(classBox, gbc);

        fieldsPanel.setBorder(BorderFactory.createTitledBorder("Параметры"));
        JScrollPane scroll = new JScrollPane(fieldsPanel);
        scroll.setPreferredSize(new Dimension(520, 280));

        warningLabel.setName("object.warning");
        warningLabel.setForeground(new Color(0xA0_60_00));
        errorLabel.setName("object.error");
        errorLabel.setForeground(new Color(0xB0_00_20));
        errorLabel.setVisible(false);

        JPanel messages = new JPanel(new BorderLayout());
        messages.setBorder(BorderFactory.createEmptyBorder(0, 16, 0, 16));
        messages.add(warningLabel, BorderLayout.NORTH);
        messages.add(errorLabel, BorderLayout.SOUTH);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
        saveButton.setName("object.save");
        cancelButton.setName("object.cancel");
        buttons.add(cancelButton);
        buttons.add(saveButton);
        saveButton.addActionListener(event -> save());
        cancelButton.addActionListener(event -> dispose());
        getRootPane().setDefaultButton(saveButton);

        JPanel south = new JPanel(new BorderLayout());
        south.add(messages, BorderLayout.CENTER);
        south.add(buttons, BorderLayout.SOUTH);

        JPanel content = new JPanel(new BorderLayout());
        content.add(top, BorderLayout.NORTH);
        content.add(scroll, BorderLayout.CENTER);
        content.add(south, BorderLayout.SOUTH);

        setContentPane(content);
        setPreferredSize(new Dimension(640, 460));
        pack();
    }

    private ListCellRenderer<? super ObjectClass> classRenderer() {
        return (list, value, index, selected, focused) -> {
            DefaultListCellRenderer label = new DefaultListCellRenderer();
            String text = value == null ? "" : value.title() + " (" + value.id() + ")";
            return label.getListCellRendererComponent(list, text, index, selected, focused);
        };
    }

    private void installClassChoices() {
        updating = true;
        try {
            classBox.removeAllItems();
            for (ObjectClass objectClass : context.model().classes().ids().stream()
                    .map(id -> context.model().classes().require(id)).toList()) {
                classBox.addItem(objectClass);
            }
            if (presenter.classId() != null) {
                for (int i = 0; i < classBox.getItemCount(); i++) {
                    if (classBox.getItemAt(i).id().equals(presenter.classId())) {
                        classBox.setSelectedIndex(i);
                        break;
                    }
                }
            }
            classBox.setEnabled(!presenter.isEditMode());
            idField.setEnabled(!presenter.isEditMode());
            if (presenter.isEditMode()) {
                idField.setText(presenter.objectId().orElse(""));
            }
        } finally {
            updating = false;
            classInitialized = true;
        }
    }

    private void rebuildFields() {
        fieldsPanel.removeAll();
        valueFields.clear();
        nullBoxes.clear();
        warnings.clear();
        updating = true;
        try {
            int row = 0;
            for (ObjectEditorPresenter.Field field : presenter.fields()) {
                GridBagConstraints gbc = new GridBagConstraints();
                gbc.insets = new Insets(3, 4, 3, 4);
                gbc.anchor = GridBagConstraints.WEST;
                gbc.fill = GridBagConstraints.HORIZONTAL;

                gbc.gridx = 0;
                gbc.gridy = row;
                gbc.weightx = 0;
                fieldsPanel.add(new JLabel(field.title() + " (" + field.type().wireName() + "):"), gbc);

                gbc.gridx = 1;
                gbc.weightx = 1;
                JTextField text = new JTextField(field.valueText(), 18);
                text.setName("object.value." + field.id());
                text.getAccessibleContext().setAccessibleName(field.title());
                text.setEnabled(!field.nullSelected());
                valueFields.put(field.id(), text);
                fieldsPanel.add(text, gbc);

                gbc.gridx = 2;
                gbc.weightx = 0;
                JCheckBox nullBox = new JCheckBox("не задано");
                nullBox.setName("object.null." + field.id());
                nullBox.setSelected(field.nullSelected());
                nullBoxes.put(field.id(), nullBox);
                fieldsPanel.add(nullBox, gbc);

                gbc.gridx = 3;
                JLabel defaultLabel = new JLabel("по умолчанию: " + field.defaultText());
                defaultLabel.setName("object.default." + field.id());
                fieldsPanel.add(defaultLabel, gbc);

                gbc.gridx = 4;
                JLabel warning = new JLabel(field.warning() == null ? " " : field.warning());
                warning.setName("object.fieldwarning." + field.id());
                warning.setForeground(new Color(0xA0_60_00));
                warnings.put(field.id(), warning);
                fieldsPanel.add(warning, gbc);

                String paramId = field.id();
                nullBox.addActionListener(event -> {
                    if (updating) {
                        return;
                    }
                    presenter.setNull(paramId, nullBox.isSelected());
                    text.setEnabled(!nullBox.isSelected());
                    refreshWarnings();
                });
                text.getDocument().addDocumentListener(new DocumentListener() {
                    @Override
                    public void insertUpdate(DocumentEvent event) {
                        changed();
                    }

                    @Override
                    public void removeUpdate(DocumentEvent event) {
                        changed();
                    }

                    @Override
                    public void changedUpdate(DocumentEvent event) {
                        changed();
                    }

                    private void changed() {
                        if (updating) {
                            return;
                        }
                        presenter.setValue(paramId, text.getText());
                        refreshWarnings();
                        errorLabel.setVisible(false);
                    }
                });
                row++;
            }
        } finally {
            updating = false;
        }
        fieldsPanel.revalidate();
        fieldsPanel.repaint();
        refreshWarnings();
    }

    private void refreshWarnings() {
        for (ObjectEditorPresenter.Field field : presenter.fields()) {
            JLabel label = warnings.get(field.id());
            if (label != null) {
                label.setText(field.warning() == null ? " " : field.warning());
            }
        }
        warningLabel.setText(presenter.warnings().isEmpty()
                ? " "
                : String.join("; ", presenter.warnings()));
    }

    private void save() {
        try {
            if (!presenter.isEditMode()) {
                presenter.setId(idField.getText());
            }
            saved = presenter.save();
        } catch (ObjectValidationException e) {
            errorLabel.setText(e.getMessage());
            errorLabel.setVisible(true);
            pack();
            return;
        } catch (RuntimeException e) {
            errorLabel.setText("Не удалось сохранить объект: " + e.getMessage());
            errorLabel.setVisible(true);
            pack();
            return;
        }
        if (onSaved != null) {
            onSaved.accept(saved);
        }
        dispose();
    }

    /** Сохранённый объект или {@code null}, если диалог отменён. */
    public Optional<Obj> saved() {
        return Optional.ofNullable(saved);
    }

    ObjectEditorPresenter presenter() {
        return presenter;
    }

    /** Доступ к компонентам для smoke-тестов. */
    public javax.swing.JComponent namedComponent(String name) {
        if ("object.id".equals(name)) {
            return idField;
        }
        if ("object.class".equals(name)) {
            return classBox;
        }
        if ("object.save".equals(name)) {
            return saveButton;
        }
        if ("object.cancel".equals(name)) {
            return cancelButton;
        }
        if (name != null && name.startsWith("object.value.")) {
            return valueFields.get(name.substring("object.value.".length()));
        }
        if (name != null && name.startsWith("object.null.")) {
            return nullBoxes.get(name.substring("object.null.".length()));
        }
        return null;
    }
}
