package ru.etu.mopis.configeditor;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.validate.DraftValidator;
import ru.etu.mopis.configeditor.validate.ValidationIssue;
import ru.etu.mopis.configeditor.yaml.DraftYamlException;

/**
 * Управление жизненным циклом редактора: открыть, проверить, сохранить, подтвердить
 * потерю изменений.
 *
 * <p>Dirty-состояние хранится здесь, а не в Swing-компонентах. Все операции, которые
 * что-то пишут на диск, делегируются {@link ConfigurationDraftService}; контроллер сам
 * файлов не трогает и не показывает диалогов — для этого есть {@link View}.</p>
 */
public final class ConfigEditorController {

    /** Представление окна; в тестах — фейк. */
    public interface View {
        void showDraft(ConfigurationDraft draft);

        void showIssues(List<ValidationIssue> issues);

        void showStatus(String message);

        void showError(String message);

        void setDirty(boolean dirty);

        void setDirectory(Path directory);
    }

    private final ConfigurationDraftService service;
    private final DraftValidator validator;
    private final View view;

    private ConfigurationDraft draft;
    private Path directory;
    private boolean dirty;

    public ConfigEditorController(ConfigurationDraftService service, DraftValidator validator,
                                  View view) {
        this.service = Objects.requireNonNull(service, "service");
        this.validator = Objects.requireNonNull(validator, "validator");
        this.view = Objects.requireNonNull(view, "view");
    }

    /** Новый пустой черновик (каталог ещё не выбран). */
    public ConfigurationDraft newDraft() {
        draft = new ConfigurationDraft();
        directory = null;
        markClean();
        view.setDirectory(null);
        view.showDraft(draft);
        view.showStatus("Новая конфигурация");
        return draft;
    }

    /** Открыть каталог конфигурации; при ошибке текущий черновик сохраняется. */
    public boolean open(Path configDir) {
        try {
            ConfigurationDraft loaded = service.load(configDir);
            draft = loaded;
            directory = configDir.toAbsolutePath().normalize();
            markClean();
            view.setDirectory(directory);
            view.showDraft(draft);
            view.showIssues(validator.validate(draft));
            view.showStatus("Открыта конфигурация: " + directory);
            return true;
        } catch (DraftYamlException e) {
            view.showError("Не удалось открыть конфигурацию: " + e.getMessage());
            return false;
        }
    }

    public Optional<ConfigurationDraft> draft() {
        return Optional.ofNullable(draft);
    }

    public Optional<Path> directory() {
        return Optional.ofNullable(directory);
    }

    public boolean isDirty() {
        return dirty;
    }

    /** Отметить изменения (вызывается presenters вкладок). */
    public void markDirty() {
        if (!dirty) {
            dirty = true;
            view.setDirty(true);
        }
    }

    /** Черновик сохранён/перечитан — изменений нет. */
    public void markClean() {
        dirty = false;
        view.setDirty(false);
    }

    /** Проверить текущий черновик без записи. */
    public List<ValidationIssue> validate() {
        if (draft == null) {
            return List.of();
        }
        List<ValidationIssue> issues = validator.validate(draft);
        view.showIssues(issues);
        long errors = issues.stream().filter(ValidationIssue::isError).count();
        long warnings = issues.size() - errors;
        view.showStatus("Проверка: ошибок " + errors + ", предупреждений " + warnings);
        return issues;
    }

    /**
     * Сохранить черновик в текущий каталог.
     *
     * @param projectRoot корень проекта для проверки пути
     */
    public ConfigurationDraftService.SaveResult save(Path projectRoot) {
        if (draft == null) {
            return ConfigurationDraftService.SaveResult.failure(List.of(), "нет открытого черновика");
        }
        if (directory == null) {
            String message = "не выбран каталог сохранения";
            view.showError(message);
            return ConfigurationDraftService.SaveResult.failure(List.of(), message);
        }
        return saveAs(directory, projectRoot);
    }

    /** Сохранить черновик в указанный каталог. */
    public ConfigurationDraftService.SaveResult saveAs(Path configDir, Path projectRoot) {
        if (draft == null) {
            return ConfigurationDraftService.SaveResult.failure(List.of(), "нет открытого черновика");
        }
        ConfigurationDraftService.SaveResult result;
        try {
            result = service.save(draft, configDir, projectRoot);
        } catch (DraftYamlException e) {
            view.showError(e.getMessage());
            return ConfigurationDraftService.SaveResult.failure(List.of(), e.getMessage());
        }
        view.showIssues(result.issues());
        if (!result.saved()) {
            view.showError(result.message());
            return result;
        }
        directory = configDir.toAbsolutePath().normalize();
        view.setDirectory(directory);
        markClean();
        view.showStatus(result.message() + ": " + directory);
        return result;
    }

    /**
     * Можно ли закрыть окно. При несохранённых изменениях решение принимает пользователь
     * через {@code confirmDiscard}; подтверждение не означает сохранение.
     */
    public boolean confirmClose(java.util.function.BooleanSupplier confirmDiscard) {
        if (!dirty) {
            return true;
        }
        return confirmDiscard.getAsBoolean();
    }
}
