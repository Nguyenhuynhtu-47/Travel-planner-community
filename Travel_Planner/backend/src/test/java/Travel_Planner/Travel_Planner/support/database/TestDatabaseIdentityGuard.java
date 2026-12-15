package Travel_Planner.Travel_Planner.support.database;

import javax.sql.DataSource;
import java.io.PrintWriter;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.Objects;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/** Fail-closed identity boundary for every Spring-managed test DataSource. */
public final class TestDatabaseIdentityGuard implements DataSource {
    private static final Pattern RUN_ID = Pattern.compile("[a-z0-9]{12}");
    private static final Pattern APPROVED_MYSQL_VERSION = Pattern.compile("^8\\.0\\.36(?:$|[-+].*)");
    private static final Pattern JDBC_URL = Pattern.compile(
            "jdbc:mysql://127\\.0\\.0\\.1:([0-9]{1,5})/(tp_it_[a-z0-9]{12}_main)(?:\\?.*)?");

    private final DataSource delegate;
    private final Target target;

    public TestDatabaseIdentityGuard(DataSource delegate, Target target) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.target = Objects.requireNonNull(target, "target");
    }

    public static Target targetFromEnvironment(Map<String, String> environment) {
        String runId = environment.get("TP_TEST_RUN_ID");
        String database = environment.get("DB_TEST_DATABASE");
        String jdbcUrl = environment.get("DB_TEST_URL");
        String username = environment.get("DB_TEST_USERNAME");
        String hostname = environment.get("TP_TEST_MYSQL_HOSTNAME");
        if (runId == null || !RUN_ID.matcher(runId).matches()
                || database == null || !database.equals("tp_it_" + runId + "_main")
                || jdbcUrl == null || username == null || !username.equals("tp_" + runId)
                || hostname == null || !hostname.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")) {
            throw new IllegalStateException("Test datasource is not attested as a per-run disposable MySQL target");
        }
        var matcher = JDBC_URL.matcher(jdbcUrl);
        if (!matcher.matches() || !database.equals(matcher.group(2))
                || Integer.parseInt(matcher.group(1)) < 1 || Integer.parseInt(matcher.group(1)) > 65535) {
            throw new IllegalStateException("Test datasource URL must use the attested loopback disposable schema");
        }
        return new Target(jdbcUrl, database, username, hostname);
    }

    public record Target(String jdbcUrl, String database, String username, String hostname) {
        public Target {
            Objects.requireNonNull(jdbcUrl);
            Objects.requireNonNull(database);
            Objects.requireNonNull(username);
            Objects.requireNonNull(hostname);
        }
    }

    private Connection verify(Connection connection) throws SQLException {
        boolean accepted = false;
        try {
            if (!target.jdbcUrl().equals(connection.getMetaData().getURL())) {
                throw new SQLException("Disposable JDBC URL does not match the attested URL");
            }
            try (Statement statement = connection.createStatement();
                 ResultSet rs = statement.executeQuery("SELECT DATABASE(), CURRENT_USER(), @@hostname, @@version")) {
                if (!rs.next()
                        || !target.database().equals(rs.getString(1))
                        || !rs.getString(2).startsWith(target.username() + "@")
                        || !target.hostname().equals(rs.getString(3))
                        || !APPROVED_MYSQL_VERSION.matcher(rs.getString(4)).matches()) {
                    throw new SQLException("Live database identity does not match the disposable test target");
                }
            }
            accepted = true;
            return (Connection) wrapJdbcObject(connection);
        } finally {
            if (!accepted) {
                try { connection.close(); } catch (SQLException ignored) { }
            }
        }
    }

    @Override public Connection getConnection() throws SQLException { return (Connection) verify(delegate.getConnection()); }
    @Override public Connection getConnection(String username, String password) throws SQLException {
        if (!target.username().equals(username)) throw new SQLException("Unexpected test datasource username");
        return (Connection) verify(delegate.getConnection(username, password));
    }
    @Override public PrintWriter getLogWriter() throws SQLException { return delegate.getLogWriter(); }
    @Override public void setLogWriter(PrintWriter out) throws SQLException { delegate.setLogWriter(out); }
    @Override public void setLoginTimeout(int seconds) throws SQLException { delegate.setLoginTimeout(seconds); }
    @Override public int getLoginTimeout() throws SQLException { return delegate.getLoginTimeout(); }
    @Override public Logger getParentLogger() { try { return delegate.getParentLogger(); } catch (Exception e) { throw new IllegalStateException(e); } }
    @Override public <T> T unwrap(Class<T> iface) throws SQLException {
        if (iface.isInstance(this)) return iface.cast(this);
        throw new SQLException("Unwrapping the guarded test datasource is prohibited");
    }
    @Override public boolean isWrapperFor(Class<?> iface) { return iface.isInstance(this); }

    private static Object wrapJdbcObject(Object jdbcObject) {
        if (jdbcObject == null) return null;
        Class<?> api = jdbcApi(jdbcObject);
        if (api == null) return jdbcObject;
        return Proxy.newProxyInstance(api.getClassLoader(), new Class<?>[]{api}, (proxy, method, args) -> {
            if (method.getName().equals("unwrap") && args != null && args.length == 1) {
                Class<?> requested = (Class<?>) args[0];
                if (requested.isInstance(proxy)) return proxy;
                throw new SQLException("Unwrapping guarded test JDBC objects is prohibited");
            }
            if (method.getName().equals("isWrapperFor") && args != null && args.length == 1) {
                return ((Class<?>) args[0]).isInstance(proxy);
            }
            try {
                return wrapJdbcObject(method.invoke(jdbcObject, args));
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        });
    }

    private static Class<?> jdbcApi(Object value) {
        if (value instanceof Connection) return Connection.class;
        if (value instanceof java.sql.DatabaseMetaData) return java.sql.DatabaseMetaData.class;
        if (value instanceof CallableStatement) return CallableStatement.class;
        if (value instanceof PreparedStatement) return PreparedStatement.class;
        if (value instanceof Statement) return Statement.class;
        if (value instanceof ResultSet) return ResultSet.class;
        return null;
    }
}
