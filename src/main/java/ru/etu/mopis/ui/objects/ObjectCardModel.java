package ru.etu.mopis.ui.objects;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import ru.etu.mopis.config.ApplicationModel;
import ru.etu.mopis.type.Obj;
import ru.etu.mopis.type.ObjectClass;
import ru.etu.mopis.type.Param;
import ru.etu.mopis.type.ParamType;
import ru.etu.mopis.ui.common.Formatters;

/**
 * Действующие параметры объекта с происхождением: собственный, унаследованный,
 * переопределённый. Используется карточкой объекта и тестируется без Swing.
 */
public final class ObjectCardModel {

    /** Происхождение параметра в классе объекта. */
    public enum Origin {
        OWN("собственный"),
        INHERITED("унаследованный"),
        OVERRIDDEN("переопределённый");

        private final String label;

        Origin(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /**
     * Строка таблицы параметров карточки.
     *
     * @param id          идентификатор параметра
     * @param title       название параметра
     * @param type        тип
     * @param origin      происхождение
     * @param value       действующее значение
     * @param defaultText значение по умолчанию в виде текста
     * @param range       диапазон
     * @param warning     предупреждение о выходе за границы или {@code null}
     */
    public record Row(String id,
                      String title,
                      ParamType type,
                      Origin origin,
                      Object value,
                      String defaultText,
                      String range,
                      String warning) {

        public String valueText() {
            return Formatters.value(value);
        }
    }

    /**
     * Карточка объекта.
     *
     * @param objectId   идентификатор объекта
     * @param classTitle название класса
     * @param rows       действующие параметры
     */
    public record Card(String objectId, String classTitle, List<Row> rows) {
    }

    private ObjectCardModel() {
    }

    /**
     * Построить карточку объекта.
     *
     * @throws IllegalArgumentException если объект не найден
     */
    public static Card build(ApplicationModel model, String objectId) {
        Obj object = model.objects().find(objectId).orElseThrow(
                () -> new IllegalArgumentException("объект не найден: " + objectId));
        ObjectClass objectClass = model.classes().require(object.classId());
        List<Row> rows = new ArrayList<>();
        for (Param param : model.classes().params(object.classId()).values()) {
            Object value = object.value(param.id());
            rows.add(new Row(param.id(), param.title(), param.type(),
                    origin(model, object.classId(), param.id()),
                    value,
                    Formatters.defaultValue(param),
                    Formatters.range(param),
                    warning(param, value)));
        }
        return new Card(object.id(), objectClass.title(), List.copyOf(rows));
    }

    private static Origin origin(ApplicationModel model, String classId, String paramId) {
        ObjectClass current = model.classes().require(classId);
        boolean own = current.ownParam(paramId).isPresent();
        boolean ancestor = false;
        Optional<String> parent = current.parentId();
        while (parent.isPresent()) {
            ObjectClass ancestorClass = model.classes().require(parent.get());
            if (ancestorClass.ownParam(paramId).isPresent()) {
                ancestor = true;
                break;
            }
            parent = ancestorClass.parentId();
        }
        if (own && ancestor) {
            return Origin.OVERRIDDEN;
        }
        return own ? Origin.OWN : Origin.INHERITED;
    }

    private static String warning(Param param, Object value) {
        String text = Formatters.rangeWarning(param, value);
        if (text != null) {
            return text;
        }
        if (value instanceof BigDecimal && !param.type().isNumeric()) {
            return "значение не соответствует типу " + param.type().wireName();
        }
        return null;
    }
}
