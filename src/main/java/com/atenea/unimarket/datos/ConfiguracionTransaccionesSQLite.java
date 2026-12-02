package com.atenea.unimarket.datos;

import java.sql.SQLException;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;

import org.hibernate.engine.spi.SessionImplementor;
import org.sqlite.SQLiteConfig.TransactionMode;
import org.sqlite.SQLiteConnection;
import org.sqlite.SQLiteErrorCode;
import org.sqlite.SQLiteException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.vendor.HibernateJpaDialect;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionDefinition;

@Configuration
public class ConfiguracionTransaccionesSQLite {

    @Bean
    JpaTransactionManager transactionManager(EntityManagerFactory fabrica) {
        return new JpaTransactionManager(fabrica) {
            @Override
            public void afterPropertiesSet() {
                super.afterPropertiesSet();
                setJpaDialect(new DialectoTransaccionesSQLite());
            }
        };
    }

    private static class DialectoTransaccionesSQLite extends HibernateJpaDialect {

        @Override
        public Object beginTransaction(EntityManager entidad, TransactionDefinition definicion) throws SQLException {
            if (definicion.isReadOnly()) {
                return super.beginTransaction(entidad, definicion);
            }

            var sesion = entidad.unwrap(SessionImplementor.class);
            var conexion = sesion.getJdbcCoordinator().getLogicalConnection().getPhysicalConnection()
                    .unwrap(SQLiteConnection.class);
            var config = conexion.getConnectionConfig();
            TransactionMode anterior = config.getTransactionMode();
            config.setTransactionMode(TransactionMode.IMMEDIATE);
            try {
                return super.beginTransaction(entidad, definicion);
            } catch (RuntimeException fallo) {
                if (NestedExceptionUtils.getMostSpecificCause(fallo) instanceof SQLiteException sqlite
                        && (sqlite.getErrorCode() & 0xff) == SQLiteErrorCode.SQLITE_BUSY.code) {
                    // The driver updates its auto-commit flag before issuing BEGIN. On SQLITE_BUSY
                    // SQLite never opened the transaction, so restore the flag before pooling it.
                    config.setAutoCommit(true);
                    throw new EscrituraSQLiteOcupadaException(fallo);
                }
                throw fallo;
            } finally {
                // The next implicit transaction and other users of this pooled connection keep
                // the default mode. The active transaction already owns the write lock.
                config.setTransactionMode(anterior);
            }
        }
    }

    public static final class EscrituraSQLiteOcupadaException extends CannotCreateTransactionException {

        EscrituraSQLiteOcupadaException(Throwable causa) {
            super("SQLite no pudo iniciar la transacción de escritura", causa);
        }
    }
}
