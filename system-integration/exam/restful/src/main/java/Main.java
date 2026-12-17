import io.javalin.Javalin;
import p6_etl.database.DatabaseResourceManager;
import p1_persistence.DatabaseSeeder;
import p4_routes.Routes;
import p4_routes.AuthRoutes;
import java.sql.SQLException;

public class Main {
    public static void main(String[] args) throws SQLException {
        Javalin app = Javalin.create();
        Routes.register(app);
        AuthRoutes.register(app);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            app.stop();
            DatabaseResourceManager.close();
        }));

        // Nulstil den normale database og indsæt 50 virkelige eksempler i hver tabel.
        DatabaseSeeder.seed();

        // Fjern // for at fordele data til shards og derefter samle dem i warehouse.
        new p6_etl.warehouse.WarehouseEtlService().run();

        app.start(7070);
    }
}
