package org.reldb.wrapd.sqldb;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.reldb.toolbox.utilities.Directory;
import org.reldb.wrapd.TestConfiguration;
import org.reldb.wrapd.compiler.DirClassLoader;
import org.reldb.wrapd.compiler.JavaCompiler;
import org.reldb.wrapd.response.Result;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.reldb.wrapd.sqldb.DbHelper.clearDb;

public class TestUpdatableTuple {

    public static class PersonTuple extends UpdatableTuple {
        public int id;
        public String name;
        public String role;

        public PersonTuple() {
            super();
        }

        public PersonTuple(Database database) {
            super(database);
        }
    }

    public static class CompositeKeyTuple extends UpdatableTuple {
        public int org_id;
        public int item_id;
        public String label;

        public CompositeKeyTuple() {
            super();
        }

        public CompositeKeyTuple(Database database) {
            super(database);
        }
    }

    public static class NoKeyTuple extends UpdatableTuple {
        public int a;
        public String b;
        public String c;

        public NoKeyTuple() {
            super();
        }

        public NoKeyTuple(Database database) {
            super(database);
        }
    }

    public static class PartialPersonTuple extends UpdatableTuple {
        public String name;
        public String role;

        public PartialPersonTuple() {
            super();
        }

        public PartialPersonTuple(Database database) {
            super(database);
        }
    }

    private Database database;

    @BeforeAll
    public static void setupTestDirectory() {
        new DbHelper(org.reldb.wrapd.sqldb.sqlite.Configuration.dbName);
    }

    @BeforeEach
    public void setupDatabase() throws SQLException {
        database = org.reldb.wrapd.sqldb.sqlite.GetDatabase.getDatabase();
        clearDb(database, new String[] {
                "$$test_updatable_person",
                "$$test_updatable_composite",
                "$$test_updatable_nopk",
                "$$test_updatable_gen"
        });
    }

    private Map<Integer, PersonTuple> loadPeople() throws SQLException {
        var rows = new LinkedHashMap<Integer, PersonTuple>();
        database.queryAll("SELECT id, name, role FROM $$test_updatable_person ORDER BY id", PersonTuple.class)
                .forEach(p -> rows.put(p.id, p));
        return rows;
    }

    @Test
    public void testUpdateUsesPrimaryKeyNotChangedColumnOldValue() throws SQLException {
        database.updateAll("CREATE TABLE $$test_updatable_person (id INTEGER PRIMARY KEY, name TEXT, role TEXT)");
        database.update("INSERT INTO $$test_updatable_person (id, name, role) VALUES (?, ?, ?)", 1, "alice", "user");
        database.update("INSERT INTO $$test_updatable_person (id, name, role) VALUES (?, ?, ?)", 2, "alice", "user");
        database.update("INSERT INTO $$test_updatable_person (id, name, role) VALUES (?, ?, ?)", 3, "bob", "user");

        List<String> executedSql = new ArrayList<>();
        database.sqlEvents.addListener(event -> {
            if ("processPreparedStatement: ".equals(event.location) && event.sqlText.startsWith("UPDATE "))
                executedSql.add(event.sqlText);
        });

        var row1 = database.queryForUpdate("SELECT id, name, role FROM $$test_updatable_person WHERE id = ?", PersonTuple.class, 1)
                .findFirst().orElseThrow();
        row1.name = "alice_renamed";
        assertTrue(UpdatableTuple.isOk(row1.update("$$test_updatable_person")));

        assertEquals(List.of("UPDATE Wrapd_test_updatable_person SET name = ? WHERE id = ?"), executedSql);

        var people = loadPeople();
        assertEquals("alice_renamed", people.get(1).name);
        assertEquals("user", people.get(1).role);
        assertEquals("alice", people.get(2).name);
        assertEquals("user", people.get(2).role);
        assertEquals("bob", people.get(3).name);
        assertEquals("user", people.get(3).role);

        executedSql.clear();
        var row3 = database.queryForUpdate("SELECT id, name, role FROM $$test_updatable_person WHERE id = ?", PersonTuple.class, 3)
                .findFirst().orElseThrow();
        row3.role = "admin";
        assertTrue(UpdatableTuple.isOk(row3.update("$$test_updatable_person")));

        assertEquals(List.of("UPDATE Wrapd_test_updatable_person SET role = ? WHERE id = ?"), executedSql);

        people = loadPeople();
        assertEquals("user", people.get(1).role);
        assertEquals("user", people.get(2).role);
        assertEquals("admin", people.get(3).role);
    }

    @Test
    public void testUpdatePrimaryKeyAndSequentialUpdates() throws SQLException {
        database.updateAll("CREATE TABLE $$test_updatable_person (id INTEGER PRIMARY KEY, name TEXT, role TEXT)");
        database.update("INSERT INTO $$test_updatable_person (id, name, role) VALUES (?, ?, ?)", 1, "alice", "user");
        database.update("INSERT INTO $$test_updatable_person (id, name, role) VALUES (?, ?, ?)", 2, "alice", "user");

        var row1 = database.queryForUpdate("SELECT id, name, role FROM $$test_updatable_person WHERE id = ?", PersonTuple.class, 1)
                .findFirst().orElseThrow();
        row1.id = 10;
        row1.name = "alice_moved";
        assertTrue(UpdatableTuple.isOk(row1.update("$$test_updatable_person")));

        // Subsequent update on the same tuple should match the updated primary key (10)
        row1.name = "alice_final";
        assertTrue(UpdatableTuple.isOk(row1.update("$$test_updatable_person")));

        // Reverting back to an earlier value on the same tuple should also work
        row1.name = "alice_moved";
        assertTrue(UpdatableTuple.isOk(row1.update("$$test_updatable_person")));

        var people = loadPeople();
        assertFalse(people.containsKey(1));
        assertEquals("alice_moved", people.get(10).name);
        assertEquals("alice", people.get(2).name);
    }

    @Test
    public void testUpdateWithNoChangesIsNoOp() throws SQLException {
        database.updateAll("CREATE TABLE $$test_updatable_person (id INTEGER PRIMARY KEY, name TEXT, role TEXT)");
        database.update("INSERT INTO $$test_updatable_person (id, name, role) VALUES (?, ?, ?)", 1, "alice", "user");

        var row1 = database.queryForUpdate("SELECT id, name, role FROM $$test_updatable_person WHERE id = ?", PersonTuple.class, 1)
                .findFirst().orElseThrow();

        List<String> executedSql = new ArrayList<>();
        database.sqlEvents.addListener(event -> {
            if ("processPreparedStatement: ".equals(event.location))
                executedSql.add(event.sqlText);
        });

        assertTrue(UpdatableTuple.isOk(row1.update("$$test_updatable_person")));
        assertTrue(executedSql.isEmpty());

        var people = loadPeople();
        assertEquals("alice", people.get(1).name);
        assertEquals("user", people.get(1).role);
    }

    @Test
    public void testUpdateWithCompositePrimaryKey() throws SQLException {
        database.updateAll("CREATE TABLE $$test_updatable_composite (org_id INTEGER, item_id INTEGER, label TEXT, PRIMARY KEY (org_id, item_id))");
        database.update("INSERT INTO $$test_updatable_composite (org_id, item_id, label) VALUES (?, ?, ?)", 1, 1, "shared");
        database.update("INSERT INTO $$test_updatable_composite (org_id, item_id, label) VALUES (?, ?, ?)", 1, 2, "shared");
        database.update("INSERT INTO $$test_updatable_composite (org_id, item_id, label) VALUES (?, ?, ?)", 2, 1, "shared");

        var item = database.queryForUpdate(
                "SELECT org_id, item_id, label FROM $$test_updatable_composite WHERE org_id = ? AND item_id = ?",
                CompositeKeyTuple.class, 1, 1)
                .findFirst().orElseThrow();
        item.label = "updated";
        assertTrue(UpdatableTuple.isOk(item.update("$$test_updatable_composite")));

        var all = database.queryAll("SELECT org_id, item_id, label FROM $$test_updatable_composite ORDER BY org_id, item_id", CompositeKeyTuple.class)
                .collect(Collectors.toList());
        assertEquals(3, all.size());
        assertEquals("updated", all.get(0).label);
        assertEquals("shared", all.get(1).label);
        assertEquals("shared", all.get(2).label);
    }

    @Test
    public void testUpdateWithoutPrimaryKeyFallsBackToAllOriginalColumnsIncludingNulls() throws SQLException {
        database.updateAll("CREATE TABLE $$test_updatable_nopk (a INTEGER, b TEXT, c TEXT)");
        database.update("INSERT INTO $$test_updatable_nopk (a, b, c) VALUES (?, ?, ?)", 1, "x", "shared");
        database.update("INSERT INTO $$test_updatable_nopk (a, b, c) VALUES (?, ?, ?)", 2, "x", "shared");
        database.update("INSERT INTO $$test_updatable_nopk (a, b, c) VALUES (?, ?, ?)", 3, null, "shared");

        assertEquals(0, database.getKeyColumnNamesFor("$$test_updatable_nopk").length);

        var row1 = database.queryForUpdate("SELECT a, b, c FROM $$test_updatable_nopk WHERE a = ?", NoKeyTuple.class, 1)
                .findFirst().orElseThrow();
        row1.c = "changed_1";
        assertTrue(UpdatableTuple.isOk(row1.update("$$test_updatable_nopk")));

        var row3 = database.queryForUpdate("SELECT a, b, c FROM $$test_updatable_nopk WHERE a = ?", NoKeyTuple.class, 3)
                .findFirst().orElseThrow();
        row3.c = "changed_3";
        assertTrue(UpdatableTuple.isOk(row3.update("$$test_updatable_nopk")));

        var rows = database.queryAll("SELECT a, b, c FROM $$test_updatable_nopk ORDER BY a", NoKeyTuple.class).collect(Collectors.toList());
        assertEquals(3, rows.size());
        assertEquals("changed_1", rows.get(0).c);
        assertEquals("shared", rows.get(1).c);
        assertEquals("changed_3", rows.get(2).c);
    }

    @Test
    public void testUpdateFallsBackToAllFieldsIfTupleOmitsPrimaryKey() throws SQLException {
        database.updateAll("CREATE TABLE $$test_updatable_person (id INTEGER PRIMARY KEY, name TEXT, role TEXT)");
        database.update("INSERT INTO $$test_updatable_person (id, name, role) VALUES (?, ?, ?)", 1, "alice", "user");
        database.update("INSERT INTO $$test_updatable_person (id, name, role) VALUES (?, ?, ?)", 2, "alice", "admin");

        var partial = database.queryForUpdate("SELECT name, role FROM $$test_updatable_person WHERE id = ?", PartialPersonTuple.class, 1)
                .findFirst().orElseThrow();
        partial.name = "alice_renamed";
        assertTrue(UpdatableTuple.isOk(partial.update("$$test_updatable_person")));

        var people = loadPeople();
        assertEquals("alice_renamed", people.get(1).name);
        assertEquals("alice", people.get(2).name);
    }

    @Test
    public void testUpdateInsideTransaction() throws SQLException {
        database.updateAll("CREATE TABLE $$test_updatable_person (id INTEGER PRIMARY KEY, name TEXT, role TEXT)");
        database.update("INSERT INTO $$test_updatable_person (id, name, role) VALUES (?, ?, ?)", 1, "alice", "user");
        database.update("INSERT INTO $$test_updatable_person (id, name, role) VALUES (?, ?, ?)", 2, "alice", "user");

        var response = database.transact(xact -> {
            var row1 = xact.queryForUpdate("SELECT id, name, role FROM $$test_updatable_person WHERE id = ?", PersonTuple.class, 1)
                    .findFirst().orElseThrow();
            row1.name = "alice_in_xact";
            assertTrue(UpdatableTuple.isOk(xact.update(row1, "$$test_updatable_person")));
            return Result.OK;
        });
        assertTrue(response.isValid() && !response.isError());

        var people = loadPeople();
        assertEquals("alice_in_xact", people.get(1).name);
        assertEquals("alice", people.get(2).name);
    }

    @Test
    public void testGeneratedUpdatableTupleFromDefiner() throws Throwable {
        database.updateAll("CREATE TABLE $$test_updatable_gen (id INTEGER PRIMARY KEY, name TEXT, role TEXT)");
        database.update("INSERT INTO $$test_updatable_gen (id, name, role) VALUES (?, ?, ?)", 1, "alice", "user");
        database.update("INSERT INTO $$test_updatable_gen (id, name, role) VALUES (?, ?, ?)", 2, "alice", "user");

        var codeDir = TestConfiguration.Directory + "SQLite/updatable_gen_code";
        Directory.rmAll(codeDir);
        var pkg = "org.reldb.wrapd.test.updatable.generated";
        var definer = new Definer(database, codeDir, pkg);
        var defined = definer.defineTable("$$test_updatable_gen");

        var compiler = new JavaCompiler(codeDir);
        var compileResult = compiler.compileJavaCode(compiler.getDefaultClassPath(), defined.generateResult.generatedFile);
        assertTrue(compileResult.compiled, compileResult.compilerMessages);

        var loader = new DirClassLoader(codeDir, pkg);
        @SuppressWarnings("unchecked")
        Class<? extends UpdatableTuple> tupleClass = (Class<? extends UpdatableTuple>) loader.forName(pkg + ".Test_updatable_genTuple");

        var row1 = database.queryForUpdate("SELECT * FROM $$test_updatable_gen WHERE id = ?", tupleClass, 1)
                .findFirst().orElseThrow();
        tupleClass.getField("name").set(row1, "alice_renamed");
        var updateMethod = tupleClass.getMethod("update");
        updateMethod.invoke(row1);

        var rows = database.queryAll("SELECT * FROM $$test_updatable_gen ORDER BY id", tupleClass).collect(Collectors.toList());
        assertEquals(2, rows.size());
        assertEquals("alice_renamed", tupleClass.getField("name").get(rows.get(0)));
        assertEquals("alice", tupleClass.getField("name").get(rows.get(1)));
    }
}
