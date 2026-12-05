package pk.wieik.scootify.db;

import java.util.List;

/** Ordered list of all schema migrations. Append new ones at the end; never reorder or edit released ones. */
public final class Migrations {
    private Migrations() {}

    public static List<Migration> all() {
        return List.of(
                new V1StageOneSchema(),
                new V2ExtendExistingTables(),
                new V3DomainTables(),
                new V4RelocationDelivery()
        );
    }
}
