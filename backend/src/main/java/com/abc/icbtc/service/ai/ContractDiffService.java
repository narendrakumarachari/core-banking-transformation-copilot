package com.abc.icbtc.service.ai;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Interface contract diff, legacy vs new (gap D, integration modernization).
 * Compares a legacy interface (e.g. a fixed-width copybook record or MT
 * message) with the new API contract (DTO / ISO 20022 fields): matched fields
 * (via the banking lexicon, so CUST_NM matches customerName), renamed fields,
 * removed and added fields, type changes, and length changes that would
 * truncate data in either direction during coexistence.
 */
@Service
public class ContractDiffService {

    public record Field(String name, String type, Integer length) {
    }

    public record Change(String kind, String legacyField, String modernField, String detail, String severity) {
    }

    public record Diff(int matched, List<Change> changes, List<String> coexistenceNotes) {
    }

    public Diff diff(List<Field> legacy, List<Field> modern) {
        List<Change> changes = new ArrayList<>();
        Set<String> usedModern = new HashSet<>();
        int matched = 0;
        for (Field l : legacy) {
            String lc = key(l.name());
            Field m = modern.stream().filter(x -> !usedModern.contains(x.name()) && key(x.name()).equals(lc))
                    .findFirst().orElse(null);
            if (m == null) {
                changes.add(new Change("REMOVED", l.name(), null, "No equivalent in the new contract: data is "
                        + "dropped unless mapped elsewhere.", "HIGH"));
                continue;
            }
            usedModern.add(m.name());
            matched++;
            if (!l.name().equalsIgnoreCase(m.name())) {
                changes.add(new Change("RENAMED", l.name(), m.name(), "Same meaning, new name.", "LOW"));
            }
            if (l.type() != null && m.type() != null && !family(l.type()).equals(family(m.type()))) {
                changes.add(new Change("TYPE_CHANGED", l.name(), m.name(), l.type() + " -> " + m.type()
                        + ": needs a conversion rule.", "MEDIUM"));
            }
            if (l.length() != null && m.length() != null && !l.length().equals(m.length())) {
                boolean shrinks = m.length() < l.length();
                changes.add(new Change(shrinks ? "TRUNCATION_RISK" : "LENGTH_EXTENDED", l.name(), m.name(),
                        l.length() + " -> " + m.length() + (shrinks ? ": new values longer than " + m.length()
                                + " are cut." : ": values longer than " + l.length()
                                + " cannot flow back to the legacy side during coexistence."),
                        shrinks ? "HIGH" : "MEDIUM"));
            }
        }
        for (Field m : modern) {
            if (!usedModern.contains(m.name())) {
                changes.add(new Change("ADDED", null, m.name(), "New field: legacy consumers will not send it; "
                        + "define a default or make it optional.", "MEDIUM"));
            }
        }
        List<String> notes = new ArrayList<>();
        if (changes.stream().anyMatch(c -> c.kind().equals("LENGTH_EXTENDED"))) {
            notes.add("During coexistence, translate new -> legacy with logged truncation (data-quality warning).");
        }
        if (changes.stream().anyMatch(c -> c.kind().equals("REMOVED"))) {
            notes.add("Removed fields need a decision: retire, map to an extension field, or keep in an archive.");
        }
        notes.add("Run both contracts in parallel behind the API gateway (strangler) and reconcile outputs.");
        return new Diff(matched, changes, notes);
    }

    private static String key(String name) {
        return String.join("", BankingLexicon.fieldWords(name)).toLowerCase(Locale.ROOT);
    }

    private static String family(String type) {
        String t = type.toUpperCase(Locale.ROOT);
        if (t.matches(".*(INT|NUM|DEC|PIC S?9|AMOUNT|NUMBER|FLOAT).*")) {
            return "NUMBER";
        }
        if (t.matches(".*(DATE|TIME).*")) {
            return "DATE";
        }
        return "TEXT";
    }
}
