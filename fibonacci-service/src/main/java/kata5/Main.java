package kata5;

public class Main {

	static void main(String[] args) throws Exception {
		Replica replica = new Replica(args[0], args[4], args[1], Integer.parseInt(args[2]));
		new Webservice(replica, new ConsulRegistry(args[3])).start();
	}
}