package org.devlive.connector;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

public class DamengDmlPump
{
    public static void main(String[] args)
            throws Exception
    {
        String url = null;
        String user = null;
        String password = null;
        String table = null;
        int rounds = 30;

        for (String arg : args) {
            if (arg.startsWith("--url=")) {
                url = arg.substring("--url=".length());
            }
            else if (arg.startsWith("--user=")) {
                user = arg.substring("--user=".length());
            }
            else if (arg.startsWith("--password=")) {
                password = arg.substring("--password=".length());
            }
            else if (arg.startsWith("--table=")) {
                table = arg.substring("--table=".length());
            }
            else if (arg.startsWith("--rounds=")) {
                rounds = Integer.parseInt(arg.substring("--rounds=".length()));
            }
        }

        if (url == null || user == null || password == null || table == null) {
            System.err.println("Missing required args --url --user --password --table");
            System.exit(1);
        }

        try (Connection connection = DriverManager.getConnection(url, user, password)) {
            connection.setAutoCommit(false);
            ensureTable(connection, table);
            for (int i = 1; i <= rounds; i++) {
                exec(connection, "INSERT INTO " + table + "(id,name) VALUES(1,'alice')");
                exec(connection, "UPDATE " + table + " SET name='alice2' WHERE id=1");
                exec(connection, "DELETE FROM " + table + " WHERE id=1");
                exec(connection, "COMMIT");
                exec(connection, "ALTER SYSTEM SWITCH LOGFILE");
                Thread.sleep(1000L);
            }
        }
    }

    private static void ensureTable(Connection connection, String table)
            throws SQLException
    {
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE " + table + " (id int primary key, name varchar(50))");
            connection.commit();
        }
        catch (SQLException ignored) {
            connection.rollback();
        }
    }

    private static void exec(Connection connection, String sql)
            throws SQLException
    {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
