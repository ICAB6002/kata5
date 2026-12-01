package kata5;

import com.google.gson.Gson;
import io.javalin.Javalin;
import io.javalin.config.JavalinConfig;
import io.javalin.http.Context;

import java.io.IOException;

public final class Webservice {
	private final Replica replica;
	private final ConsulRegistry registry;
	private final Gson gson = new Gson();

	public Webservice(Replica replica, ConsulRegistry registry) {
		this.replica = replica;
		this.registry = registry;
	}

	public void start() throws IOException, InterruptedException {
		Javalin app = Javalin.create(this::init).start(replica.host(), replica.port());
		try {
			registry.register(replica);
			System.out.println("Registered : " + replica.id() + " in " + replica.service() + " as " + replica.address() + ":" + replica.port());
		} catch (IOException | InterruptedException | RuntimeException failure) {
			app.stop();
			throw failure;
		}
	}

	private void init(JavalinConfig config) {
		config.routes.get("/", this::fibonacci);
		config.routes.get("/health", this::health);
	}

	private void health(Context context) {
		context.result("OK");
	}

	private void fibonacci(Context context) {
		context.header("X-Node", replica.id());
		String n = context.queryParam("n");
		try {
			int terms = Integer.parseInt(n);
			if (terms < 0 || terms > FibonacciSeries.MAX_TERMS) throw new NumberFormatException();
			context.status(200).contentType("application/json").result(gson.toJson(FibonacciSeries.calculate(terms)));
		} catch (NumberFormatException e) {
			context.status(400).contentType("text/plain; charset=utf-8")
					.result("n debe ser un número entero entre 0 y " + FibonacciSeries.MAX_TERMS);
		}
	}
}