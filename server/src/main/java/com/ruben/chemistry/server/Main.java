package com.ruben.chemistry.server;

import com.ruben.chemistry.server.http.EndpointFactory;
import com.ruben.chemistry.server.http.Server;
import com.ruben.chemistry.server.molecule.MoleculeStore;
import com.ruben.chemistry.server.resource.HealthEndpoint;
import com.ruben.chemistry.server.resource.MoleculeEndpoint;
import com.ruben.chemistry.server.resource.MoleculeLibraryEndpoint;
import com.ruben.chemistry.server.resource.OptionsEndpoint;
import com.ruben.chemistry.server.resource.QueryLibraryEndpoint;
import com.ruben.chemistry.server.resource.StudioSocketEndpoint;
import com.ruben.chemistry.server.ws.SocketEndpointFactory;
import com.ruben.chemistry.server.ws.WebSocketServer;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Starts the HTTP and WebSocket servers.
 * Ports come from the arguments, else {@code PORT} / {@code WS_PORT}, else 8080 and the HTTP port plus one.
 */
public final class Main
{
    private static final int DEFAULT_PORT = 8080;
    private static final int THREADS = 8;

    private Main()
    {
    }

    public static void main(String[] args) throws IOException
    {
        ExecutorService executor = Executors.newFixedThreadPool(THREADS);
        int httpPort = port(args);

        // both servers share one store, so HTTP-stored molecules can be opened in editing sessions
        MoleculeStore molecules = new MoleculeStore();

        List<EndpointFactory> httpEndpoints = List.of(
                HealthEndpoint::new,
                () -> new MoleculeEndpoint(molecules),
                MoleculeLibraryEndpoint::new,
                OptionsEndpoint::new,
                QueryLibraryEndpoint::new
        );

        List<SocketEndpointFactory> socketEndpoints = List.of(
                () -> new StudioSocketEndpoint(molecules)
        );

        Server server = new Server(httpPort, executor);
        httpEndpoints.forEach(server::add);

        WebSocketServer sockets = new WebSocketServer(socketPort(args, httpPort));
        socketEndpoints.forEach(sockets::add);

        Runtime.getRuntime().addShutdownHook(new Thread(() ->
        {
            sockets.stop();
            server.stop();
            executor.shutdown();
        }));

        server.start();
        sockets.start();

        System.out.println("==== SERVER STARTED ====");
        System.out.println("HTTP listening on http://localhost:" + server.port());
        System.out.println("WS listening on http://localhost:" + sockets.port());
    }

    private static int port(String[] args)
    {
        String given = args.length > 0 ? args[0] : System.getenv("PORT");
        return given == null || given.isBlank() ? DEFAULT_PORT : Integer.parseInt(given.trim());
    }

    private static int socketPort(String[] args, int httpPort)
    {
        String given = args.length > 1 ? args[1] : System.getenv("WS_PORT");

        // the default is derived rather than 0 (any free port) so the front-end can guess it
        return given == null || given.isBlank() ? httpPort + 1 : Integer.parseInt(given.trim());
    }
}
