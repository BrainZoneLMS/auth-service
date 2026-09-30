package com.lms.auth.unit;

import com.lms.auth.controller.PingController;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.connection.Connection;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import javax.sql.DataSource;
import java.io.PrintWriter;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.Statement;
import java.util.Map;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PingControllerTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ConnectionFactory rabbitConnectionFactory;

    @InjectMocks
    private PingController pingController;

    /**
     * Tạo Fake DataSource thuần không phụ thuộc bytecode inlining của ByteBuddy trên JDK 24.
     */
    private DataSource createFakeDataSource(boolean shouldFail) {
        return new DataSource() {
            @Override
            public java.sql.Connection getConnection() throws SQLException {
                if (shouldFail) {
                    throw new SQLException("Connection refused by test");
                }
                return createFakeConnection();
            }

            @Override
            public java.sql.Connection getConnection(String username, String password) throws SQLException {
                return getConnection();
            }

            @Override public PrintWriter getLogWriter() { return null; }
            @Override public void setLogWriter(PrintWriter out) {}
            @Override public void setLoginTimeout(int seconds) {}
            @Override public int getLoginTimeout() { return 0; }
            @Override public Logger getParentLogger() throws SQLFeatureNotSupportedException { return null; }
            @Override public <T> T unwrap(Class<T> iface) { return null; }
            @Override public boolean isWrapperFor(Class<?> iface) { return false; }
        };
    }

    private java.sql.Connection createFakeConnection() {
        return (java.sql.Connection) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[]{java.sql.Connection.class},
                new InvocationHandler() {
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
                        if ("createStatement".equals(method.getName())) {
                            return createFakeStatement();
                        }
                        if ("getMetaData".equals(method.getName())) {
                            return createFakeMetaData();
                        }
                        if ("close".equals(method.getName())) {
                            return null;
                        }
                        return null;
                    }
                }
        );
    }

    private Statement createFakeStatement() {
        return (Statement) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[]{Statement.class},
                (proxy, method, args) -> {
                    if ("executeQuery".equals(method.getName())) {
                        return createFakeResultSet();
                    }
                    if ("close".equals(method.getName())) {
                        return null;
                    }
                    return null;
                }
        );
    }

    private ResultSet createFakeResultSet() {
        return (ResultSet) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[]{ResultSet.class},
                new InvocationHandler() {
                    private int count = 0;
                    @Override
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        if ("next".equals(method.getName())) {
                            return count++ == 0;
                        }
                        if ("getLong".equals(method.getName())) {
                            return 3L;
                        }
                        return null;
                    }
                }
        );
    }

    private DatabaseMetaData createFakeMetaData() {
        return (DatabaseMetaData) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class<?>[]{DatabaseMetaData.class},
                (proxy, method, args) -> {
                    if ("getDatabaseProductName".equals(method.getName())) {
                        return "PostgreSQL";
                    }
                    if ("getDatabaseProductVersion".equals(method.getName())) {
                        return "16.0";
                    }
                    if ("getURL".equals(method.getName())) {
                        return "jdbc:postgresql://localhost:5432/auth_db";
                    }
                    return null;
                }
        );
    }

    @Test
    @DisplayName("pingAll - return UP when all dependencies are connected")
    void testPingAllSuccess() {
        ReflectionTestUtils.setField(pingController, "serverPort", "8081");
        ReflectionTestUtils.setField(pingController, "appName", "auth-service");
        ReflectionTestUtils.setField(pingController, "dataSource", createFakeDataSource(false));

        // Mock Redis
        RedisConnectionFactory redisConnFactory = mock(RedisConnectionFactory.class);
        RedisConnection redisConn = mock(RedisConnection.class);
        when(redisTemplate.getConnectionFactory()).thenReturn(redisConnFactory);
        when(redisConnFactory.getConnection()).thenReturn(redisConn);
        when(redisConn.ping()).thenReturn("PONG");

        // Mock RabbitMQ
        Connection rabbitConn = mock(Connection.class);
        when(rabbitConnectionFactory.createConnection()).thenReturn(rabbitConn);
        when(rabbitConnectionFactory.getHost()).thenReturn("localhost");
        when(rabbitConnectionFactory.getPort()).thenReturn(5672);

        ResponseEntity<Map<String, Object>> response = pingController.pingAll();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("UP", response.getBody().get("status"));
        assertEquals("auth-service", response.getBody().get("service"));
    }

    @Test
    @DisplayName("pingDb - return DOWN when database throws exception")
    void testPingDbFailure() {
        ReflectionTestUtils.setField(pingController, "dataSource", createFakeDataSource(true));

        ResponseEntity<Map<String, Object>> response = pingController.pingDb();

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("DOWN", response.getBody().get("status"));
    }

    @Test
    @DisplayName("pingRedis - return UP when Redis responds PONG")
    void testPingRedisSuccess() {
        RedisConnectionFactory redisConnFactory = mock(RedisConnectionFactory.class);
        RedisConnection redisConn = mock(RedisConnection.class);
        when(redisTemplate.getConnectionFactory()).thenReturn(redisConnFactory);
        when(redisConnFactory.getConnection()).thenReturn(redisConn);
        when(redisConn.ping()).thenReturn("PONG");

        ResponseEntity<Map<String, Object>> response = pingController.pingRedis();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("UP", response.getBody().get("status"));
        assertEquals("PONG", response.getBody().get("ping"));
    }

    @Test
    @DisplayName("pingRabbitmq - return UP when RabbitMQ creates connection successfully")
    void testPingRabbitmqSuccess() {
        Connection rabbitConn = mock(Connection.class);
        when(rabbitConnectionFactory.createConnection()).thenReturn(rabbitConn);
        when(rabbitConnectionFactory.getHost()).thenReturn("localhost");
        when(rabbitConnectionFactory.getPort()).thenReturn(5672);

        ResponseEntity<Map<String, Object>> response = pingController.pingRabbitmq();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("UP", response.getBody().get("status"));
    }
}
