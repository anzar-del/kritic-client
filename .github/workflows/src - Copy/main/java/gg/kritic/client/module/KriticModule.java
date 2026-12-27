package gg.kritic.client.module;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class KriticModule {
    public enum Category {
        RENDERING("Rendering"),
        MEMORY("Memory"),
        COMBAT("Combat"),
        HUD("HUD");

        public final String label;

        Category(String label) {
            this.label = label;
        }
    }

    public enum SettingType {
        BOOLEAN,
        INT,
        STRING
    }

    public static class Setting {
        public final String key;
        public final String label;
        public final SettingType type;
        public final int min;
        public final int max;
        public Object value;
        public final Object defaultValue;

        public Setting(String key, String label, boolean defaultValue) {
            this.key = key;
            this.label = label;
            this.type = SettingType.BOOLEAN;
            this.min = 0;
            this.max = 1;
            this.value = defaultValue;
            this.defaultValue = defaultValue;
        }

        public Setting(String key, String label, int defaultValue, int min, int max) {
            this.key = key;
            this.label = label;
            this.type = SettingType.INT;
            this.min = min;
            this.max = max;
            this.value = defaultValue;
            this.defaultValue = defaultValue;
        }

        public Setting(String key, String label, String defaultValue) {
            this.key = key;
            this.label = label;
            this.type = SettingType.STRING;
            this.min = 0;
            this.max = 0;
            this.value = defaultValue;
            this.defaultValue = defaultValue;
        }

        public boolean asBool() {
            return value instanceof Boolean b ? b : (Boolean) defaultValue;
        }

        public int asInt() {
            if (value instanceof Number n) {
                return Math.max(min, Math.min(max, n.intValue()));
            }
            return (Integer) defaultValue;
        }

        public String asString() {
            return value instanceof String s ? s : String.valueOf(defaultValue);
        }
    }

    public final String id;
    public final String name;
    public final Category category;
    public final String description;
    public final boolean defaultEnabled;
    public final boolean isNew;
    public final boolean isNative;
    public boolean enabled;
    public boolean favorite;
    public final Map<String, Setting> settings = new LinkedHashMap<>();

    public KriticModule(
            String id,
            String name,
            Category category,
            String description,
            boolean defaultEnabled,
            boolean isNew,
            boolean isNative
    ) {
        this.id = id;
        this.name = name;
        this.category = category;
        this.description = description;
        this.defaultEnabled = defaultEnabled;
        this.enabled = defaultEnabled;
        this.isNew = isNew;
        this.isNative = isNative;
        this.favorite = false;
    }

    public KriticModule addBool(String key, String label, boolean defaultValue) {
        settings.put(key, new Setting(key, label, defaultValue));
        return this;
    }

    public KriticModule addInt(String key, String label, int defaultValue, int min, int max) {
        settings.put(key, new Setting(key, label, defaultValue, min, max));
        return this;
    }

    public KriticModule addString(String key, String label, String defaultValue) {
        settings.put(key, new Setting(key, label, defaultValue));
        return this;
    }

    public boolean getBool(String key, boolean fallback) {
        Setting s = settings.get(key);
        return s != null ? s.asBool() : fallback;
    }

    public int getInt(String key, int fallback) {
        Setting s = settings.get(key);
        return s != null ? s.asInt() : fallback;
    }

    public String getString(String key, String fallback) {
        Setting s = settings.get(key);
        return s != null ? s.asString() : fallback;
    }

    public List<Setting> settingList() {
        return new ArrayList<>(settings.values());
    }
}
