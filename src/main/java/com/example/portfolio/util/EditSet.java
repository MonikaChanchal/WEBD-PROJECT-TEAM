package com.example.portfolio.util;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Helper around the comma separated "editedFields" column. */
public final class EditSet {
    private final Set<String> fields = new LinkedHashSet<>();

    private EditSet() {}

    public static EditSet parse(String csv) {
        EditSet e = new EditSet();
        if (csv != null && !csv.isBlank()) {
            for (String s : csv.split(",")) {
                if (!s.isBlank()) e.fields.add(s.trim());
            }
        }
        return e;
    }

    public boolean has(String f) { return fields.contains(f); }
    public void add(String f) { fields.add(f); }
    public List<String> list() { return new ArrayList<>(fields); }
    public String toCsv() { return String.join(",", fields); }
}
