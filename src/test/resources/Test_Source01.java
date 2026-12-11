package <tuplepackage>;

/* NOTE: This is a template. Content will be replaced at runtime. See <db>, <dbpackage>, and <tuplepackage>. */

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.sql.SQLException;
import java.util.HashMap;

import org.reldb.wrapd.sqldb.Database;
import org.reldb.wrapd.sqldb.UpdatableTuple;
import org.reldb.wrapd.sqldb.<dbpackage>.GetDatabase;

public class Test<db>_Source01 {

    private static void populateABC(Database database) throws Exception {
        for (var i = 1000; i < 1010; i++) {
            var tuple = new AbcTuple(database);
            tuple.a = i;
            tuple.b = i * 2;
            tuple.c = Integer.toString(i * 10);
            tuple.insert();
        }
    }

    private static void populateXYZ(Database database) throws Exception {
        for (var i = 1005; i < 1015; i++) {
            var tuple = new XyzTuple(database);
            tuple.x = i;
            tuple.y = i * 2;
            tuple.z = Integer.toString(i * 100);
            tuple.insert();
        }
    }

    @Test
    public void testABC01() throws Exception {
        var database = GetDatabase.getDatabase();
        ClearABC.update(database);
        populateABC(database);
        System.out.println("== ABC ==");
        Abc.query(database)
                .forEach(row -> System.out.println("Row: a = " + row.a + " b = " + row.b + " c = " + row.c));
    }

    @Test
    public void testXYZ01() throws Exception {
        var database = GetDatabase.getDatabase();
        ClearXYZ.update(database);
        populateXYZ(database);
        System.out.println("== XYZ (1007) ==");
        Xyz.query(database, 1007)
                .forEach(row -> System.out.println("Row: x = " + row.x + " y = " + row.y + " z = " + row.z));
    }

    @Test
    public void testABC02() throws Exception {
        var database = GetDatabase.getDatabase();
        ClearABC.update(database);
        populateABC(database);
        ClearABCWhere.update(database, 1007);
        System.out.println("== ABC ==");
        Abc.query(database)
                .forEach(row -> System.out.println("Row: a = " + row.a + " b = " + row.b + " c = " + row.c));
    }

    @Test
    public void testABC03() throws Exception {
        var database = GetDatabase.getDatabase();
        ClearABC.update(database);
        populateABC(database);
        ClearABCWhere.update(database, 1007);
        System.out.println("== ABC with 1007 removed ==");
        Abc.query(database)
                .forEach(row -> System.out.println("Row: a = " + row.a + " b = " + row.b + " c = " + row.c));
        Abc.queryForUpdate(database)
                .forEach(row -> {
                    row.b += 100;
                    try {
                        assertTrue(UpdatableTuple.isOk(row.update()));
                    } catch (SQLException e) {
                        fail("Row update failed due to: " + e);
                    }
                });
        System.out.println("== ABC updated with b += 100 ==");
        Abc.query(database)
                .forEach(row -> {
                    System.out.println("Row: a = " + row.a + " b = " + row.b + " c = " + row.c);
                    assertEquals(row.a * 2 + 100, row.b);
                });
    }

    @Test
    public void testABC04() throws Exception {
        var database = GetDatabase.getDatabase();
        ClearABC.update(database);
        for (var i = 1; i <= 3; i++) {
            var tuple = new AbcTuple(database);
            tuple.a = i;
            tuple.b = 42;
            tuple.c = (i <= 2) ? "alice" : "bob";
            tuple.insert();
        }
        SelectABCWhere.queryForUpdate(database, 1)
                .forEach(row -> {
                    row.c = "alice_renamed";
                    try {
                        assertTrue(UpdatableTuple.isOk(row.update()));
                    } catch (SQLException e) {
                        fail("Row update failed due to: " + e);
                    }
                });
        SelectABCWhere.queryForUpdate(database, 3)
                .forEach(row -> {
                    row.b = 99;
                    try {
                        assertTrue(UpdatableTuple.isOk(row.update()));
                    } catch (SQLException e) {
                        fail("Row update failed due to: " + e);
                    }
                });
        var rows = new HashMap<Integer, AbcTuple>();
        Abc.query(database).forEach(row -> rows.put(row.a, row));
        assertEquals(3, rows.size());
        assertEquals("alice_renamed", rows.get(1).c);
        assertEquals(42, rows.get(1).b);
        assertEquals("alice", rows.get(2).c);
        assertEquals(42, rows.get(2).b);
        assertEquals("bob", rows.get(3).c);
        assertEquals(99, rows.get(3).b);
    }

    @Test
    public void testABC05() throws Exception {
        var database = GetDatabase.getDatabase();
        ClearABC.update(database);
        populateABC(database);
        Abc.queryForUpdate(database)
                .forEach(row -> {
                    try {
                        assertTrue(UpdatableTuple.isOk(row.update()));
                    } catch (SQLException e) {
                        fail("No-op row update failed due to: " + e);
                    }
                });
        Abc.query(database)
                .forEach(row -> assertEquals(row.a * 2, row.b));
    }

    @Test
    public void testJoin01() throws Exception {
        var database = GetDatabase.getDatabase();
        ClearABC.update(database);
        ClearXYZ.update(database);
        populateABC(database);
        populateXYZ(database);
        System.out.println("== ABCJoinXYZ ==");
        JoinABCXYZ.query(database)
                .forEach(row -> System.out.println("Row: a = " + row.a + " b = " + row.b + " c = " + row.c +
                        " x = " + row.x + " y = " + row.y + " z = " + row.z));
        System.out.println("== ABCJoinXYZWhere (1002, 1008) ==");
        JoinABCXYZWhere.query(database, 1002, 1008)
                .forEach(row -> System.out.println("Row: a = " + row.a + " b = " + row.b + " c = " + row.c +
                        " x = " + row.x + " y = " + row.y + " z = " + row.z));
    }

    @Test
    public void testValueOf01() throws Exception {
        System.out.println("== ValueOfABCb ==");
        var database = GetDatabase.getDatabase();
        ClearABC.update(database);
        populateABC(database);
        var result = ValueOfABCb.valueOf(database);
        System.out.println("Result is " + result.get());
        assertEquals(2000, result.get());
    }

    @Test
    public void testValueOf02() throws Exception {
        System.out.println("== ValueOfXYZz ==");
        var database = GetDatabase.getDatabase();
        ClearXYZ.update(database);
        populateXYZ(database);
        var result = ValueOfXYZz.valueOf(database, 1007);
        System.out.println("Result is " + result.get());
        assertEquals("100700", result.get());
    }

    @Test
    public void testValueOf03() throws Exception {
        System.out.println("== ValueOfXYZz (no rows) ==");
        var database = GetDatabase.getDatabase();
        ClearXYZ.update(database);
        populateXYZ(database);
        var result = ValueOfXYZz.valueOf(database, 99999);
        assertEquals(true, !result.isPresent());
    }

    @Test
    public void testDAL_abc01() throws Exception {
        var database = GetDatabase.getDatabase();
        var dal = new DatabaseAbstractionLayer(database);
        dal.clearABC();
        populateABC(database);
        System.out.println("== ABC ==");
        dal.abc()
            .forEach(row -> System.out.println("Row: a = " + row.a + " b = " + row.b + " c = " + row.c));
    }
}