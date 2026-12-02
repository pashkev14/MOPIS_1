package ru.etu.mopis.configeditor.draft;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Наследование параметров в черновике: действующий набор класса и происхождение параметра.
 *
 * <p>Расчёт повторяет правила {@code ClassRegistry}, но работает с изменяемым черновиком
 * и не бросает исключений на незавершённой конфигурации: циклы обрываются, а о них
 * сообщает {@code DraftValidator}.</p>
 */
public final class DraftGraph {

    /** Происхождение параметра в действующем наборе класса. */
    public enum Origin {
        /** Объявлен только в этом классе. */
        OWN,
        /** Унаследован без изменений. */
        INHERITED,
        /** Объявлен здесь и полностью заменяет параметр родителя. */
        OVERRIDDEN
    }

    /**
     * Действующий параметр класса.
     *
     * @param param      описание из черновика
     * @param origin     происхождение
     * @param declaredIn класс, где параметр объявлен последним
     */
    public record EffectiveParam(ParamDraft param, Origin origin, String declaredIn) {
    }

    private final Map<String, ClassDraft> byId = new LinkedHashMap<>();

    public DraftGraph(List<ClassDraft> classes) {
        Objects.requireNonNull(classes, "classes");
        for (ClassDraft classDraft : classes) {
            byId.putIfAbsent(classDraft.getId(), classDraft);
        }
    }

    public Optional<ClassDraft> find(String classId) {
        return Optional.ofNullable(byId.get(classId));
    }

    public Set<String> ids() {
        return byId.keySet();
    }

    /** Цепочка от корня к классу; при цикле расчёт обрывается на повторе. */
    public List<String> lineage(String classId) {
        List<String> chain = new ArrayList<>();
        Set<String> guard = new LinkedHashSet<>();
        String current = classId;
        while (current != null && guard.add(current)) {
            ClassDraft classDraft = byId.get(current);
            if (classDraft == null) {
                break;
            }
            chain.add(0, current);
            current = classDraft.getParentId().orElse(null);
        }
        return chain;
    }

    /** Действующие параметры класса в порядке объявления. */
    public Map<String, EffectiveParam> effective(String classId) {
        Map<String, EffectiveParam> result = new LinkedHashMap<>();
        List<String> chain = lineage(classId);
        if (chain.isEmpty() || !chain.contains(classId)) {
            return result;
        }
        for (String ancestorId : chain) {
            ClassDraft ancestor = byId.get(ancestorId);
            if (ancestor == null) {
                continue;
            }
            boolean self = ancestorId.equals(classId);
            for (ParamDraft param : ancestor.getParameters()) {
                boolean existed = result.containsKey(param.getId());
                Origin origin = self
                        ? (existed ? Origin.OVERRIDDEN : Origin.OWN)
                        : Origin.INHERITED;
                result.put(param.getId(), new EffectiveParam(param, origin, ancestorId));
            }
        }
        return result;
    }

    /**
     * Классы, которые можно выбрать родителем: все, кроме самого класса и его потомков
     * (иначе получится цикл).
     */
    public List<ClassDraft> parentCandidates(String classId) {
        Set<String> forbidden = new LinkedHashSet<>(descendants(classId));
        forbidden.add(classId);
        List<ClassDraft> candidates = new ArrayList<>();
        for (ClassDraft classDraft : byId.values()) {
            if (!forbidden.contains(classDraft.getId())) {
                candidates.add(classDraft);
            }
        }
        return candidates;
    }

    /** Все потомки класса (без самого класса). */
    public Set<String> descendants(String classId) {
        Set<String> result = new LinkedHashSet<>();
        collectDescendants(classId, result);
        return result;
    }

    /** Появится ли цикл, если классу {@code classId} назначить родителя {@code parentId}. */
    public boolean wouldCreateCycle(String classId, String parentId) {
        if (parentId == null || parentId.isBlank()) {
            return false;
        }
        if (parentId.equals(classId)) {
            return true;
        }
        return descendants(classId).contains(parentId);
    }

    /** Незамкнутая ли цепочка наследования (есть цикл). */
    public boolean hasCycle(String classId) {
        Set<String> guard = new LinkedHashSet<>();
        String current = classId;
        while (current != null) {
            if (!guard.add(current)) {
                return true;
            }
            ClassDraft classDraft = byId.get(current);
            current = classDraft == null ? null : classDraft.getParentId().orElse(null);
        }
        return false;
    }

    private void collectDescendants(String classId, Set<String> result) {
        if (classId == null || !byId.containsKey(classId)) {
            return;
        }
        for (ClassDraft classDraft : byId.values()) {
            if (classDraft.getParentId().filter(classId::equals).isPresent()
                    && result.add(classDraft.getId())) {
                collectDescendants(classDraft.getId(), result);
            }
        }
    }
}
