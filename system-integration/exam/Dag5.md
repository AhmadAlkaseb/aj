# Dag 4 – Eksamensspørgsmål

# Teoretiske spørgsmål

## 26. Explain how do gRPC APIs work, including their advantages and typical use cases

**Svar:**

gRPC is a framework for remote procedure calls (RPC), created by Google. It lets a program call functions on another system almost as if they were local functions.

**How it works**

1. The service and its messages are defined in a `.proto` file, which is the contract between client and server.
2. Client and server code is generated from the file. The client gets a **stub**, which is an object with the same methods as the server.
3. When the client calls a method on the stub, the message is converted to Protobuf's binary format (**marshalling**) and sent over HTTP/2.
4. The server converts the message back (**unmarshalling**), runs the method and sends the response back in the same way.

In our client, the remote call looks like a normal method call ([ChatClient.java, lines 39-41](exam/gRPC/src/main/java/p6_client/ChatClient.java#L39-L41)):

```java
return blockingStub.createRoom(CreateRoomRequest.newBuilder()
        .setRoomName(roomName)
        .build());
```

**The four types of RPC**

| Type                    | Client sends  | Server sends  | Example                    |
| ----------------------- | ------------- | ------------- | -------------------------- |
| Unary                   | One message   | One message   | Our `CreateRoom`           |
| Server streaming        | One message   | Many messages | Streaming logs             |
| Client streaming        | Many messages | One message   | Uploading a file in chunks |
| Bidirectional streaming | Many messages | Many messages | Our `Chat`                 |

In bidirectional streaming, both sides can send whenever they want, so a message does not need to be answered before the next one is sent.

**Advantages**

- **Fast communication:** binary messages are usually smaller and faster to process than JSON, and HTTP/2 can handle many calls over one connection.
- **Strict contracts:** the `.proto` file defines exactly which methods, fields and datatypes are allowed.
- **Code generation:** client and server code can be generated for many programming languages from the same file.
- **Streaming** is built in.

**Disadvantages**

- Browsers cannot call a gRPC API directly. They need a proxy, such as gRPC-Web.
- Binary messages cannot be read directly by people, so testing requires tools such as `grpcurl` or Postman.
- Responses are not cached as easily as `GET` requests in REST.

**Typical use cases**

- **Microservices**, where internal services need to communicate quickly and often.
- **Live applications**, such as chat, games and IoT devices, where messages are sent continuously. Our chat API is an example.

**Compared to REST:** REST focuses on **resources**, such as `GET /rooms/1`. gRPC focuses on **actions**, such as `CreateRoom`. REST is often a better choice for public APIs, while gRPC is well suited to internal communication.

## 27. How is a gRPC API's syntax specified?

**Svar:**

The syntax is specified in `.proto` files using **Protocol Buffers (Protobuf)**, which is gRPC's **IDL** (Interface Description Language). A file normally starts with the version, `syntax = "proto3";`, followed by the package name, imports and options. It then defines two main things:

**1. Services:** the methods that can be called, including their request and response types. The `stream` keyword decides the type of RPC. From [chat.proto, lines 15-18](exam/gRPC/src/main/java/p4_grpc/chat.proto#L15-L18):

```proto
service ChatService {
  rpc CreateRoom(CreateRoomRequest) returns (RoomResponse);
  rpc Chat(stream ChatMessageRequest) returns (stream ChatMessageResponse);
}
```

`CreateRoom` is unary because it does not use `stream`. `Chat` is bidirectional because it uses `stream` on both sides.

**2. Messages:** what the requests and responses contain. From [chat_messages.proto, lines 28-33](exam/gRPC/src/main/java/p1_persistence/model/chat_messages.proto#L28-L33):

```proto
message ChatMessageResponse {
  string room_id = 1;
  string sender = 2;
  string content = 3;
  int32 sent_at = 4;
}
```

Each field has a datatype, a name and a unique field number. The number is not a value. It identifies the field in the binary format, so it should not be changed once the API is in use.

**Other syntax**

- **Datatypes:** for example `string`, `int32`, `bool`, `double` and `bytes`.
- **`repeated`:** the field is a list, such as `repeated string names = 1;`.
- **`enum`:** a fixed set of values. In `proto3`, the first value must be `0`.

**Naming conventions**

| Element                        | Style                  | Example               |
| ------------------------------ | ---------------------- | --------------------- |
| Services, methods and messages | `UpperCamelCase`       | `ChatMessageResponse` |
| Fields                         | `lower_snake_case`     | `room_id`             |
| Enum values                    | `SCREAMING_SNAKE_CASE` | `ROOM_OPEN`           |

**From `.proto` to code:** the compiler `protoc` generates classes in the chosen programming language. In our project, Maven does this when the project is compiled.

**Compared to SOAP:** the `.proto` file has the same role as WSDL and XSD. It is the contract between client and server.

## 28. Explain at least 3 security attacks that affect APIs and how to prevent/minimise them

**Svar:**

| Attack        | What the attacker does                                        | Main protection                             |
| ------------- | ------------------------------------------------------------- | ------------------------------------------- |
| SQL injection | Sends input that is run as SQL                                | Parameterised queries                       |
| XSS           | Gets a script to run in another user's browser                | Output encoding, input validation and CSP   |
| CSRF          | Makes a logged-in user's browser send an unwanted request     | CSRF token, `SameSite` cookies, Origin check |
| Brute force   | Tries many passwords or tokens                                | Rate limiting, slow password hashing, MFA   |

**1. SQL injection**

If input is placed directly in the SQL text, a value such as `' OR '1'='1` can change the meaning of the query. The attacker can then read, change or delete data.

The solution is to send the SQL and the values separately. From [ChatRepository.java, lines 34-41](exam/websockets/src/main/java/p2_dao/ChatRepository.java#L34-L41):

```java
INSERT INTO chat_messages (room_id, sender, content)
VALUES (?, ?, ?)
// ...
return db.queryForMap(sql, room, sender, content);
```

The database user should also have as few permissions as possible, so a successful attack does less damage.

**2. XSS (Cross-Site Scripting)**

An attacker saves a script, for example as a chat message. If a web page later shows the message as HTML, the script runs in the other users' browsers. It can then read data and act as the user.

- **Output encoding** is the most important protection: the client must show the data as text, not as HTML.
- **Input validation:** our chat rejects `<` and `>` ([XssProtection.java, lines 14-25](exam/websockets/src/main/java/p5_security/xss/XssProtection.java#L14-L25)).
- **Content Security Policy (CSP)** is an extra layer that tells the browser which scripts it may run ([XssProtection.java, lines 14-19](exam/restful/src/main/java/p5_security/xss/XssProtection.java#L14-L19)).

**3. CSRF (Cross-Site Request Forgery)**

The browser sends cookies automatically. A malicious page can therefore make the user's browser send a request to an API where the user is already logged in.

- **CSRF token:** a secret value that another website cannot read, and which must be sent with the request. We use this in the GraphQL API ([CsrfProtection.java, line 15](exam/graphql/src/main/java/p5_security/csrf/CsrfProtection.java#L15)).
- **`SameSite` cookies:** the browser does not send the cookie with most requests from other sites.
- **Origin check:** the REST API rejects changes from unknown origins ([CsrfProtection.java, lines 27-30](exam/restful/src/main/java/p5_security/csrf/CsrfProtection.java#L27-L30)).

CSRF is mainly a problem with cookies. A bearer token in the `Authorization` header is not added automatically by the browser.

**4. Brute force**

Our GraphQL API stores passwords with BCrypt, which is deliberately slow, and gives the same error for an unknown user and a wrong password ([AuthenticationService.java, lines 45-50](exam/graphql/src/main/java/p5_security/authentication/AuthenticationService.java#L45-L50)). We have not implemented rate limiting, which would be an important improvement.

## 29. Explain the difference between RBAC and ABAC and when to use each one

**Svar:**

Both are models for **authorization**, which decides what a user is allowed to do. This is different from **authentication**, which decides who the user is.

**RBAC (Role-Based Access Control)** gives access based on the user's **role**. Permissions are given to roles, and roles are given to users.

> An `admin` can delete books. A `reader` can only read them.

**ABAC (Attribute-Based Access Control)** gives access based on **attributes** and rules. The attributes can describe:

- **The user:** department, age or location.
- **The resource:** owner, status or classification.
- **The action:** read, edit or delete.
- **The environment:** time, IP address or device.

> A doctor can read a journal if the patient belongs to the doctor's department, and it is during working hours.

|               | RBAC                                        | ABAC                                       |
| ------------- | ------------------------------------------- | ------------------------------------------ |
| Based on      | Roles                                       | Attributes and rules                       |
| Precision     | Coarse                                      | Fine                                       |
| Complexity    | Simple to understand and check              | Harder to design, test and debug           |
| Main weakness | Many special cases give too many roles      | Difficult to see who has access to what    |
| Use it when   | Access follows fixed job functions          | Access depends on the context or the data  |

**When to use each one**

- **RBAC** fits most systems with a few clear user groups, such as an online shop with customers, employees and administrators.
- **ABAC** fits systems with detailed or changing rules, such as healthcare, banks and large organisations.
- **Both together** is common: the role gives the basic access, and attributes limit it, such as "an editor can only edit their own articles".

**In code**, the difference could look like this in Spring Security (example, not from our project):

```java
@PreAuthorize("hasRole('ADMIN')")                          // RBAC
@PreAuthorize("#article.owner == authentication.name")     // ABAC
```

**In our project** we use neither model fully. The GraphQL API only checks that the user is logged in, with `@PreAuthorize("isAuthenticated()")` ([BookController.java, lines 31-33](exam/graphql/src/main/java/p3_controller/BookController.java#L31-L33)). The user is created without roles ([BearerTokenFilter.java, line 72](exam/graphql/src/main/java/p5_security/authentication/BearerTokenFilter.java#L72)), so all logged-in users can delete books. RBAC would be a natural next step, where only an `admin` can delete.

## 30. Explain HTTP authentication and token-based authentication. How can cookie-based authentication be secured?

**Svar:**

**HTTP authentication**

This is a standard that is built into HTTP:

1. The client requests a protected resource.
2. The server answers `401 Unauthorized` with the header `WWW-Authenticate`, which tells which scheme to use.
3. The client sends the request again with the header `Authorization`.

The simplest scheme is **Basic**, where the username and password are sent with every request:

```http
Authorization: Basic YWxpY2U6c2VjcmV0
```

The value is only Base64-encoded, **not encrypted**, so anyone can decode it. Basic must therefore only be used over HTTPS. Another scheme is **Digest**, which sends a hash instead of the password, but it is rarely used today.

**Token-based authentication**

1. The user logs in once with a username and password.
2. The server returns a token.
3. The client sends the token with the following requests, normally as `Authorization: Bearer <token>`.
4. The server validates the token each time.

The password is only sent at login, and the token can expire and be revoked. Bearer tokens use the same `Authorization` header as HTTP authentication, but the credential is a temporary token instead of the password.

In our GraphQL API, `login` returns the token, and [BearerTokenFilter.java, lines 56-69](exam/graphql/src/main/java/p5_security/authentication/BearerTokenFilter.java#L56-L69) checks it on each request.

**Cookie-based authentication**

After login, the server saves a session and sends its ID in a cookie. The browser then sends the cookie automatically with each request. This is easy to use, but it makes **CSRF** possible, and a stolen cookie gives access to the session.

**How cookies are secured**

| Protection                | What it does                                                      |
| ------------------------- | ----------------------------------------------------------------- |
| `HttpOnly`                | JavaScript cannot read the cookie, so XSS cannot steal it directly |
| `Secure`                  | The cookie is only sent over HTTPS                                |
| `SameSite=Strict` or `Lax` | Limits when the cookie is sent from other sites, against CSRF     |
| `Path` and `Domain`       | Limit where the cookie is sent                                    |
| `Max-Age`                 | Gives the cookie a short lifetime                                 |
| CSRF token                | Extra protection for requests that change data                    |
| New session ID at login   | Prevents session fixation                                         |
| Delete session at logout  | The old cookie can no longer be used                              |

The session ID must also be long and random, so it cannot be guessed.

**Example from our project:** the WebSocket server's session cookie uses the three most important flags ([application.yml, lines 14-24](exam/websockets/src/main/resources/application.yml#L14-L24), shown without comments):

```yaml
servlet:
  session:
    cookie:
      http-only: true
      secure: true
      same-site: strict
```

This session is anonymous and is used for CSRF protection, not for login, but a login cookie should be secured in the same way.

## 31. In token-based authentication: What is a bearer token? How can a token be stored? Why is it important to harden an authentication token and how can it be hardened?

**Svar:**

**What is a bearer token?**

A bearer token gives access to whoever **has** it ("bearer" means the one who carries it). The server does not check whether the sender is the rightful owner. It works like cash: if someone steals it, they can use it.

```http
Authorization: Bearer <token>
```

There are two types:

- **Opaque token:** a random string without content. The server must look it up. Our GraphQL API uses this.
- **Self-contained token:** the token contains the information itself and is signed, such as a JWT. Our REST API uses this.

**How can a token be stored?**

In the client:

| Storage          | Advantage                                 | Disadvantage                                |
| ---------------- | ----------------------------------------- | ------------------------------------------- |
| `localStorage`   | Simple, and survives a browser restart    | Can be read by JavaScript, so XSS can steal it |
| `sessionStorage` | Is deleted when the tab is closed         | Can also be read by JavaScript              |
| Memory (variable) | Is not saved and is harder to steal      | Disappears when the page is reloaded        |
| `HttpOnly` cookie | Cannot be read by JavaScript             | Is sent automatically, so it needs CSRF protection |

For browsers, a cookie with `HttpOnly`, `Secure` and `SameSite` is often the safest choice. Mobile apps should use the system's secure storage, such as Keychain on iOS.

On the server, only a **hash** of an opaque token should be saved, in the same way as with passwords.

**Why harden it?**

The token replaces the password after login. If it is stolen or guessed, the attacker can act as the user, and the server cannot see the difference. Hardening makes the token harder to steal, and limits the damage if it happens.

**How can it be hardened?**

- **Randomness:** the token must be impossible to guess.
- **Short lifetime:** a stolen token only works for a short time. A refresh token can be used to get a new one.
- **Hashing on the server:** a leaked database does not reveal usable tokens.
- **Revocation:** the token stops working at logout.
- **HTTPS:** the token cannot be read on the network. It should never be placed in a URL or a log.
- **Validation of JWTs:** check the signature, algorithm, expiry, issuer and audience.
- **Binding to the client:** the token only works together with something else the client has, such as a key (DPoP or mTLS) or a fingerprint in an `HttpOnly` cookie. It is then no longer a pure bearer token.

**In our GraphQL API** ([AuthenticationService.java, lines 53-61](exam/graphql/src/main/java/p5_security/authentication/AuthenticationService.java#L53-L61)):

```java
byte[] bytes = new byte[32];
random.nextBytes(bytes);
String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
tokens.save(new AuthToken(hash(token), user.get().getId(), Instant.now().plus(1, ChronoUnit.HOURS)));
```

The token has 256 random bits from `SecureRandom`, expires after one hour, and is only saved as a SHA-256 hash. It is deleted at logout. SHA-256 is enough here because the token is long and random. Passwords are easier to guess, so they need a slow algorithm such as BCrypt.

**In our REST API**, the JWT lasts 15 minutes. Its signature and claims are checked ([AccessTokenValidator.java, lines 35-47](exam/restful/src/main/java/p5_security/authentication/jwt/AccessTokenValidator.java#L35-L47)), and its ID is saved in Redis when it is revoked.

**Possible improvement:** neither API binds the token to the client, so a stolen token can be used until it expires or is revoked.

## 36. Explain the differences between constant polling, long polling, and WebSockets

**Svar:**

All three are ways for a client to get new data from the server. In normal HTTP, the server can only answer a request. It cannot contact the client by itself.

**Constant polling (short polling):** the client asks at fixed intervals, such as every 5 seconds. The server answers immediately, even if there is nothing new.

```text
Client: Anything new?  → Server: No
(wait 5 seconds)
Client: Anything new?  → Server: Yes, 1 message
```

**Long polling:** the client sends a request, and the server **keeps it open** until there is new data or a timeout. The client then immediately sends a new request.

```text
Client: Anything new?  → Server waits ... → Yes, 1 message
Client: Anything new?  → Server waits ...
```

**WebSockets:** the client opens **one connection**, which stays open. Both sides can send messages whenever they want.

```text
Client ↔ Server: open connection, messages in both directions
```

|                    | Constant polling                    | Long polling                         | WebSockets                         |
| ------------------ | ----------------------------------- | ------------------------------------ | ---------------------------------- |
| Direction          | Client asks                         | Client asks, server waits to answer  | Both directions                    |
| Connection         | New request at each interval        | New request after each response      | One permanent connection           |
| Delay              | Up to the whole interval            | Low                                  | Very low                           |
| Unnecessary traffic | High, many empty responses         | Lower                                | Low, small message headers         |
| Server load        | Many requests                       | Many open requests                   | Many open connections              |
| Complexity         | Very simple                         | Medium                               | Highest                            |

**When to use each one**

- **Constant polling:** when data changes rarely or a delay is acceptable, such as checking the status of a report every minute.
- **Long polling:** when updates should arrive quickly, but WebSockets are not supported or are blocked by a proxy.
- **WebSockets:** when both sides send often and with low delay, such as chat and games. We use them for our chat.

If only the server needs to send, **SSE** is often a simpler choice than WebSockets.

## 37. Explain what do WebSockets consist of, including use cases, and advantages and disadvantages

**Svar:**

WebSocket is a protocol that gives a **permanent two-way connection** between client and server over one TCP connection. It is **full-duplex**, which means both sides can send at the same time.

**WebSockets consist of**

**1. The handshake:** the connection starts as a normal HTTP request, where the client asks to change protocol:

```http
GET /ws/chat HTTP/1.1
Host: localhost
Upgrade: websocket
Connection: Upgrade
Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==
Sec-WebSocket-Version: 13
```

The server accepts:

```http
HTTP/1.1 101 Switching Protocols
Upgrade: websocket
Connection: Upgrade
Sec-WebSocket-Accept: s3pPLMBiTxaQ9kYGzzhZRbK+xOo=
```

**2. Frames:** after the handshake, data is sent in small frames instead of HTTP messages. There are data frames (text or binary) and control frames (`ping` and `pong` to check the connection, and `close` to end it).

**3. The URL:** `ws://` is unencrypted, and `wss://` is encrypted with TLS. Our address is `wss://localhost/ws/chat`.

**4. Events:** the code reacts to events. In the browser they are `open`, `message`, `error` and `close`:

```javascript
const socket = new WebSocket("wss://localhost/ws/chat");
socket.onmessage = event => console.log(event.data);
```

On our server, the same events are handled by the methods `afterConnectionEstablished`, `handleTextMessage`, `handleTransportError` and `afterConnectionClosed` in [ChatHandler.java, lines 72-142](exam/websockets/src/main/java/p4_websocket/ChatHandler.java#L72-L142).

**Use cases**

- Chat and online games.
- Tools where several people edit the same document.
- Live dashboards and trading, especially if the client also sends often.

**Advantages**

- Both sides can send at any time, with low delay.
- Little overhead per message, because HTTP headers are not sent each time.
- Works directly in all modern browsers.
- Can send both text and binary data.

**Disadvantages**

- **Harder to scale:** the server must remember each open connection. With several servers, they need to share messages, for example through Redis.
- **No fixed message format:** we have to define our own message types, errors and IDs.
- **No automatic reconnection:** the client must handle this itself.
- **No normal HTTP features** after the handshake, such as status codes and caching.
- **Security:** browsers do not apply CORS to WebSockets, so the server must check `Origin` itself. We do this in [WebSocketConfig.java, line 32](exam/websockets/src/main/java/p4_websocket/WebSocketConfig.java#L32).

# Praktiske spørgsmål

## 26. Explain the WebSockets implementation of the gRPC API's unary RPC (show in code). Compare both implementations

**Svar:**

The unary RPC is `CreateRoom`: one request and one response. WebSockets do not have RPC types, only messages. We therefore built the same behaviour ourselves with a message type and a `requestId`.

**1. The messages:** the client sends JSON with three fields, defined in [ChatRequest.java, lines 7-13](exam/websockets/src/main/java/p1_persistence/model/ChatRequest.java#L7-L13):

```json
{ "type": "createRoom", "requestId": "abc-123", "payload": { "room_name": "Exam" } }
```

The response has the same structure:

```json
{ "type": "roomCreated", "requestId": "abc-123",
  "payload": { "room_id": "<uuid>", "room_name": "Exam", "created_at": 1798617600 } }
```

**2. The server chooses the operation:** `type` decides which method is called, in [ChatHandler.java, lines 168-173](exam/websockets/src/main/java/p4_websocket/ChatHandler.java#L168-L173):

```java
switch (request.type()) {
    case "createRoom" -> createRoom(connection, request.payload(), requestId);
    case "joinRoom" -> joinRoom(connection, request.payload(), requestId);
    case "chat" -> chat(connection, request.payload(), requestId);
    default -> throw new IllegalArgumentException("Unknown message type");
}
```

**3. The server creates the room and answers:** [ChatHandler.java, lines 176-180](exam/websockets/src/main/java/p4_websocket/ChatHandler.java#L176-L180)

```java
private void createRoom(Connection connection, JsonNode payload, String requestId) throws IOException {
    String name = readTextField(payload, "room_name");
    Map<String, Object> room = chatController.createRoom(name);
    send(connection, "roomCreated", requestId, room);
}
```

The response is only sent to the client that asked. The connection stays open afterwards.

**4. The client waits for the right response:** [ChatClient.java, lines 110-122](exam/websockets/src/main/java/p6_client/ChatClient.java#L110-L122)

```java
String requestId = UUID.randomUUID().toString();
CompletableFuture<JsonNode> result = new CompletableFuture<>();
pendingRequests.put(requestId, result);
// ... sends the message
return result.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
```

The `requestId` is needed because chat messages from others can arrive on the same connection before the response. When a message with the same ID arrives, `onWebSocketText` completes the waiting request ([lines 133-147](exam/websockets/src/main/java/p6_client/ChatClient.java#L133-L147)).

**Comparison**

|                             | gRPC                                       | WebSockets                                   |
| --------------------------- | ------------------------------------------ | -------------------------------------------- |
| Contract                    | `rpc CreateRoom` in `chat.proto`           | Our own JSON format, defined in the code     |
| Choice of operation         | The generated code calls the method        | `switch` on `type`                           |
| Format                      | Binary Protobuf                            | JSON text                                    |
| Datatypes                   | Decided by the `.proto` file               | We check them ourselves in `readTextField`   |
| Matching request and response | Automatic, each call has its own HTTP/2 stream | `requestId`                              |
| Sending the response        | `onNext` and `onCompleted`                 | `send` with type `roomCreated`               |
| Room name already exists    | Status `ALREADY_EXISTS`                    | `error` message with code `ALREADY_EXISTS`   |
| CSRF check                  | Session and token in metadata on each call | Token in the first message on the connection |

**Conclusion:** gRPC fits this operation better, because request and response are built in. With WebSockets we had to write that part ourselves. The advantage of WebSockets is that browsers can use them directly, and the messages are easy to read.

## 27. Explain the WebSockets implementation of the gRPC API's bidirectional streaming RPC (show in code). Compare both implementations

**Svar:**

The bidirectional RPC is `Chat`. It fits WebSockets well, because a WebSocket connection already lets both sides send whenever they want.

**1. The connection:** `/ws/chat` is registered in [WebSocketConfig.java, lines 26-36](exam/websockets/src/main/java/p4_websocket/WebSocketConfig.java#L26-L36):

```java
registry
        .addHandler(chatHandler, "/ws/chat")
        .setAllowedOrigins(allowedOrigins)
        .addInterceptors(new CsrfHandshakeInterceptor());
```

When a client connects, the server saves the connection in a map ([ChatHandler.java, lines 80-83](exam/websockets/src/main/java/p4_websocket/ChatHandler.java#L80-L83)). The client must then send a valid CSRF token within 10 seconds, or the connection is closed.

**2. The client joins a room:** `joinRoom` checks that the room exists and saves it on the connection ([lines 182-185](exam/websockets/src/main/java/p4_websocket/ChatHandler.java#L182-L185)):

```java
connection.room = chatController.requireExistingRoom(readTextField(payload, "room_id"));
send(connection, "roomJoined", requestId, Map.of("room_id", connection.room));
```

**3. The client sends a message:** `chat` validates it, saves it in the database and sends it to the room ([lines 187-196](exam/websockets/src/main/java/p4_websocket/ChatHandler.java#L187-L196)):

```java
Map<String, Object> savedMessage = chatController.chat(room, sender, content);
connection.room = room;
broadcast(connection, requestId, savedMessage);
```

**4. The server sends to everyone in the room:** `broadcast` goes through all connections and skips clients in other rooms ([lines 234-251](exam/websockets/src/main/java/p4_websocket/ChatHandler.java#L234-L251)):

```java
for (Connection recipient : connections.values()) {
    if (!recipient.authenticated || !sender.room.equals(recipient.room)) {
        continue;
    }
    // ...
    send(recipient, "chatMessage", recipientRequestId, message);
```

The sender also gets the message, with the `requestId`, as a confirmation. `send` uses `synchronized`, so only one message is written to a connection at a time ([lines 257-266](exam/websockets/src/main/java/p4_websocket/ChatHandler.java#L257-L266)).

**5. The client receives:** `onWebSocketText` runs each time a message arrives, also when the client has not sent anything ([ChatClient.java, lines 126-151](exam/websockets/src/main/java/p6_client/ChatClient.java#L126-L151)).

**Comparison**

|                      | gRPC                                             | WebSockets                                         |
| -------------------- | ------------------------------------------------ | -------------------------------------------------- |
| Two-way communication | `stream` on both sides in `chat.proto`          | Built into the connection                          |
| Receiving            | `onNext` on a `StreamObserver`                   | `handleTextMessage`                                |
| Sending              | `responseObserver.onNext(...)`                   | `socket.sendMessage(...)`                          |
| Ending               | `onCompleted`, or `onError` with a status        | A close frame with a code                          |
| Joining a room       | Automatically with the first valid message       | With `joinRoom`, or with the first message         |
| Changing room        | Not allowed on the same stream                   | Allowed, the connection's room is replaced         |
| After an error, such as invalid text | The stream is ended              | The client gets an `error`, and the connection continues |
| Finding recipients   | A set of streams for each room                   | Goes through all connections and compares the room |
| Several operations   | `CreateRoom` is a separate call                  | All operations share the same connection           |

The biggest practical difference is that a gRPC client **must send a message before it can receive** from the room. With WebSockets, the client can join and only listen.

**What is the same:** both validate the text, save the message **before** it is sent out, and send it to everyone in the room, including the sender. Both also keep the connections in memory, so the chat only works with one server. With several servers, we would need a shared channel, such as Redis Pub/Sub.

**Conclusion:** WebSockets are the best choice if the chat should run in a browser. gRPC is the best choice between backend services, where a strict contract and generated code are an advantage.
