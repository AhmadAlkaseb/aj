package p5_security.csrf;

import io.grpc.*;

// gRPC har ikke browserens CSRF-mekanisme. Dette er vores eksplicitte session/token-kontrol.
public final class CsrfSessionInterceptor implements ServerInterceptor {
    public static final Metadata.Key<String> SESSION_ID =
            Metadata.Key.of("x-session-id", Metadata.ASCII_STRING_MARSHALLER);
    public static final Metadata.Key<String> CSRF_TOKEN =
            Metadata.Key.of("x-csrf-token", Metadata.ASCII_STRING_MARSHALLER);
    private final CsrfSessionRegistry sessions;

    public CsrfSessionInterceptor(CsrfSessionRegistry sessions) { this.sessions = sessions; }

    @Override
    public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
            ServerCall<ReqT, RespT> call, Metadata headers, ServerCallHandler<ReqT, RespT> next) {
        String sessionId = headers.get(SESSION_ID);
        String token = headers.get(CSRF_TOKEN);
        // Afvis manglende, udløbne eller forkert kombinerede sessioner og tokens.
        if (!sessions.isValid(sessionId, token)) {
            call.close(Status.UNAUTHENTICATED.withDescription(
                    "Gyldig session og tilhørende CSRF-token kræves"), new Metadata());
            return new ServerCall.Listener<>() { };
        }
        return new ForwardingServerCallListener.SimpleForwardingServerCallListener<>(
                next.startCall(call, headers)) {
            private boolean ended;

            @Override
            public void onMessage(ReqT message) {
                if (ended) return;
                // En igangværende chat må ikke sende nye beskeder efter sessionens udløb.
                if (!sessions.isValid(sessionId, token)) {
                    ended = true;
                    call.close(Status.UNAUTHENTICATED.withDescription("Sessionen er udløbet"), new Metadata());
                    return;
                }
                super.onMessage(message);
            }

            @Override
            public void onHalfClose() {
                if (!ended) super.onHalfClose();
            }
        };
    }
}
