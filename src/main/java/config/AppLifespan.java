package config;

import com.minihttp.core.lifespan.Lifespan;
import lombok.extern.slf4j.Slf4j;
import repository.manager.schema.SchemaGenerator;

@Slf4j
public class AppLifespan implements Lifespan {
    @Override
    public void startup() {
        SchemaGenerator.Mode ddlMode = SchemaGenerator.Mode.from(DBProperties.get("db.ddl-auto", "none"));
        new SchemaGenerator().execute(ddlMode, "model.domain");
    }

    @Override
    public void shutdown() {
        if (PooledDataSource.getDataSource() instanceof AutoCloseable pool) {
            try {
                pool.close();
            } catch (Exception e) {
                log.error("Failed to close connection pool", e);
            }
        }
    }
}
