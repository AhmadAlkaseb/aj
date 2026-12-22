import p0_bootstrap.ServerApplication;

public class Main {
    public static final int GRPC_PORT = ServerApplication.GRPC_PORT;
    public static final int HTTP_PORT = ServerApplication.HTTP_PORT;

    public static void main(String[] args) throws Exception {
        ServerApplication.run(args);
    }
}
