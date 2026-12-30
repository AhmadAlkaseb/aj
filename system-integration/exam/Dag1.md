# Eksamensspørgsmål

# Praktiske spørgsmål

## 1. Where exactly is a specific integration taking place? Point to concrete lines of code and explain what is happening

**Svar:**

System integration is when separate systems communicate and use each other's functionality or data to solve a task together. Our REST API integrates with two other systems: **Keycloak** and **Redis**.

**Example 1: REST API → Keycloak (login)**

The user logs in on Keycloak's own login page and is sent back with a one-time code. The REST API then sends an HTTP `POST` to Keycloak to exchange that code for an access token. The integration takes place in [KeycloakOAuthService.java, lines 78-84](exam/restful/src/main/java/p5_security/authentication/oauth/KeycloakOAuthService.java#L78-L84):

```java
var request = HttpRequest.newBuilder(URI.create(
                AuthSettings.ISSUER + "/protocol/openid-connect/token"))
        .timeout(Duration.ofSeconds(10))
        .header("Content-Type", "application/x-www-form-urlencoded")
        .POST(HttpRequest.BodyPublishers.ofString(form)).build();
// ...
var response = http.send(request, HttpResponse.BodyHandlers.ofString());
```

`http.send(...)` is the exact line where our API calls Keycloak. Keycloak answers with JSON containing the access token.

**Example 2: REST API → Redis (is the token revoked?)**

On logout, the token's ID is saved in Redis until the token expires. Each time a protected endpoint is called, the API first validates the bearer token and then asks Redis whether it has been revoked. The check is made in [AccessTokenValidator.java, line 71](exam/restful/src/main/java/p5_security/authentication/jwt/AccessTokenValidator.java#L71), and the call to Redis is in [TokenRevocationStore.java, lines 31-33](exam/restful/src/main/java/p5_security/authentication/redis/TokenRevocationStore.java#L31-L33):

```java
public boolean isRevoked(String tokenId) {
    try (Jedis redis = new Jedis(redisAddress)) {
        return redis.exists("revoked:" + tokenId);
```

If the ID exists in Redis, the API returns `401 Unauthorized`, even if the token has not expired yet.

## 22. Explain the gRPC API's proto file (show code)

**Svar:**

Our gRPC API has two proto files. Together they form the contract between client and server.

**1. [chat_messages.proto](exam/gRPC/src/main/java/p1_persistence/model/chat_messages.proto#L12-L33)** defines the messages, meaning the data that is sent and received:

```proto
message CreateRoomRequest {
  string room_name = 1;
}

message RoomResponse {
  string room_id = 1;
  string room_name = 2;
  int32 created_at = 3;
}
```

Each field has a datatype, a name and a number. The number is not a value. It is the field number that identifies the field in the binary format. The file also defines `ChatMessageRequest` and `ChatMessageResponse`.

**2. [chat.proto](exam/gRPC/src/main/java/p4_grpc/chat.proto#L13-L18)** imports the messages and defines the service with its two RPC methods, `CreateRoom` and `Chat`:

```proto
import "p1_persistence/model/chat_messages.proto";

service ChatService {
  rpc CreateRoom(CreateRoomRequest) returns (RoomResponse);
  rpc Chat(stream ChatMessageRequest) returns (stream ChatMessageResponse);
}
```

Both files use `proto3` syntax. When Maven compiles the project, Java classes for the messages and the service are generated from them.

## 23. Explain how was the gRPC API's unary RPC implemented (show code)

**Svar:**

In a unary RPC, the client sends one request and gets one response. We use it for `CreateRoom`, where the user creates a chat room.

**1. The contract:** [chat.proto, line 16](exam/gRPC/src/main/java/p4_grpc/chat.proto#L16)

```proto
rpc CreateRoom(CreateRoomRequest) returns (RoomResponse);
```

It is unary because `stream` is not used on either the request or the response.

**2. The generated code:** When Maven compiles the project, the Protobuf plugin generates [ChatServiceGrpc.java, line 34](exam/gRPC/target/generated-sources/protobuf/grpc-java/app/grpc/generated/ChatServiceGrpc.java#L34), where the method is marked as unary:

```java
.setType(io.grpc.MethodDescriptor.MethodType.UNARY)
```

**3. The server:** We extend the generated base class and override `createRoom` in [ChatGrpcService.java, lines 33-63](exam/gRPC/src/main/java/p4_grpc/ChatGrpcService.java#L33-L63):

```java
ChatRoom room = chatService.createRoom(request.getRoomName());
responseObserver.onNext(RoomResponse.newBuilder()
        .setRoomId(room.id().toString())
        .setRoomName(room.name())
        .setCreatedAt(Math.toIntExact(room.createdAt().getEpochSecond()))
        .build());
responseObserver.onCompleted();
```

The room is saved in the database, `onNext` sends the single response, and `onCompleted` ends the call. Errors are sent with `onError`, for example `ALREADY_EXISTS` if the room name is taken.

**4. The client:** [ChatClient.java, lines 36-42](exam/gRPC/src/main/java/p6_client/ChatClient.java#L36-L42) uses a blocking stub, so it waits for the response before continuing.

## 24. Explain how was the gRPC API's bidirectional streaming RPC implemented (show code)

**Svar:**

In bidirectional streaming, the client and server can both send many messages over the same RPC call, independently of each other. We use it for `Chat`.

**1. The contract:** [chat.proto, line 17](exam/gRPC/src/main/java/p4_grpc/chat.proto#L17)

```proto
rpc Chat(stream ChatMessageRequest) returns (stream ChatMessageResponse);
```

It is bidirectional because `stream` is used on **both** the request and the response. With `stream` only on the response, it would be server streaming.

**2. The generated code:** [ChatServiceGrpc.java, line 65](exam/gRPC/target/generated-sources/protobuf/grpc-java/app/grpc/generated/ChatServiceGrpc.java#L65) marks the method as bidirectional:

```java
.setType(io.grpc.MethodDescriptor.MethodType.BIDI_STREAMING)
```

**3. The server:** `chat` is implemented in [ChatGrpcService.java, lines 67-161](exam/gRPC/src/main/java/p4_grpc/ChatGrpcService.java#L67-L161):

```java
public StreamObserver<ChatMessageRequest> chat(
        StreamObserver<ChatMessageResponse> responseObserver) {
```

There is one `StreamObserver` for each direction:

- The returned observer receives messages from the client.
- `responseObserver` sends messages to the client.

Each time the client sends a message, `onNext` runs. It validates and saves the message, adds the client to the room on its first message, and calls [broadcast](exam/gRPC/src/main/java/p4_grpc/ChatGrpcService.java#L163-L176), which sends the message to everyone in the room, including the sender:

```java
subscribers.forEach(subscriber -> {
    synchronized (subscriber) {
        subscriber.onNext(response);
    }
});
```

When the client is finished, `onCompleted` removes it from the room and closes the stream.

**4. The client:** [ChatClient.java, lines 44-51](exam/gRPC/src/main/java/p6_client/ChatClient.java#L44-L51) uses an asynchronous stub, so it can send and receive at the same time.

## 25. Run the gRPC API tests and explain the messages and responses

**Svar: tests to be fixed**

# Teoretiske spørgsmål

## 26. Explain how do gRPC APIs work, including their advantages and typical use cases

**Svar:**

gRPC is a framework for remote procedure calls (RPC). It lets a program call functions on another system almost as if they were local functions.

**How it works**

1. The service and its messages are defined in a `.proto` file, which is the contract between client and server.
2. Client and server code is generated from the file. The client gets a **stub**, which is an object with the same methods as the server.
3. When the client calls a method on the stub, the message is converted to Protobuf's binary format and sent over HTTP/2.
4. The server runs the method and sends the response back in the same way.

In our client, the remote call looks like a normal method call ([ChatClient.java, lines 39-41](exam/gRPC/src/main/java/p6_client/ChatClient.java#L39-L41)):

```java
return blockingStub.createRoom(CreateRoomRequest.newBuilder()
        .setRoomName(roomName)
        .build());
```

**The four types of RPC**

| Type                    | Client sends  | Server sends  |
| ----------------------- | ------------- | ------------- |
| Unary                   | One message   | One message   |
| Server streaming        | One message   | Many messages |
| Client streaming        | Many messages | One message   |
| Bidirectional streaming | Many messages | Many messages |

In bidirectional streaming, both sides can send whenever they want, so a message does not need to be answered before the next one is sent.

**Advantages**

- **Fast communication:** binary messages are usually smaller and faster to process than JSON, and HTTP/2 can handle many calls over one connection.
- **Strict contracts:** the `.proto` file defines exactly which methods, fields and datatypes are allowed.
- **Code generation:** client and server code can be generated for many programming languages from the same file.
- **Streaming** is built in.

**Typical use cases**

- **Microservices**, where internal services need to communicate quickly and often.
- **Live applications**, such as chat, where messages are sent continuously. Our chat API is an example.

## 27. How is a gRPC API's syntax specified?

**Svar:**

The syntax is specified in `.proto` files using **Protocol Buffers (Protobuf)**. A file normally starts with the version, `syntax = "proto3";`, and then defines two main things:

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

Each field has a datatype, a name and a unique field number. The number identifies the field in the binary format, so it should not be changed once the API is in use.

## 1. Explain what does the monolith software architecture consist of and its advantages and disadvantages regarding system integration, including database scaling

**Svar:**

A monolith is an application that is built and deployed as **one single unit**. The user interface, business logic and data access are part of the same application and usually share one database. It suits smaller systems where scalability is not a priority.

**Advantages**

- Easy to understand, develop and deploy, because there is only one application.
- Internal integration is simple and fast, because the modules call each other directly in the code instead of over a network.
- Data is easy to keep consistent, because everything can use the same database and transactions.

**Disadvantages**

- It often becomes tightly coupled, so a change in one place can affect other parts.
- It gets harder to maintain as it grows, and even a small change requires the whole application to be deployed again.
- The whole application must be scaled, even if only one part is under pressure.
- An integration with an external system is part of the same application, so a failure there can affect everything.

**Database scaling**

- **Vertical scaling:** the database server gets more CPU, RAM or storage. It is simple and keeps one database, but it is expensive and has a physical limit.
- **Horizontal scaling:** the load is spread across several database servers. This adds complexity. It can be done with:
  - **Replication:** copies of the database handle reads, but the copies can be slightly behind.
  - **Sharding:** the data is split between databases, so the application must know where the data is. Our REST API does this by choosing one of three shards from the author's ID in [ShardRouting.java, lines 10-14](exam/restful/src/main/java/p6_etl/sharding/ShardRouting.java#L10-L14).

## 2. Explain what does the n-tier software architecture consist of and its advantages and disadvantages regarding system integration

**Svar:**

N-tier architecture splits an application into several tiers that can run on separate machines. There are usually three:

1. **Presentation tier:** the user interface.
2. **Business tier:** the business logic and rules.
3. **Data tier:** the database and storage of data.

Each tier normally only communicates with the tier next to it, so the presentation tier does not access the database directly.

*Tiers* are a physical separation, while *layers* are a logical separation inside the code.

**Advantages**

- Each tier can be developed, deployed and scaled independently, as long as the interface between the tiers stays the same.
- Integration has a clear place. For example, other systems can use the business tier through an API and reuse the same rules.
- A tier can be replaced without rewriting the rest.
- Better security, because the database can be hidden behind the business tier.

**Disadvantages**

- The tiers depend on each other, so a change to an interface can cause problems in another tier. A new field often requires changes in all three.
- Communication between tiers goes over the network, which adds latency.
- If one tier fails, the whole application may stop working.
- The business tier can still become one large monolith.

## 3. Explain what does the enterprise SOA software architecture consist of and its advantages and disadvantages regarding system integration

**Svar:**

Enterprise SOA (Service-Oriented Architecture) splits a company's functionality into **reusable services** that are shared across the organisation. The services are typically connected through an **Enterprise Service Bus (ESB)**. The bus routes messages between the services and can translate between different protocols and data formats, such as SOAP/XML.

**Advantages**

- Functionality is reused, which reduces duplication. For example, several systems can use the same customer service.
- Services are loosely coupled to each other, because they communicate through the bus instead of directly.
- It is good for integrating different and older systems, because the bus can translate between them.
- Services can be scaled separately.

**Disadvantages**

- It is expensive and complex to implement and maintain.
- The ESB can become a bottleneck and a **single point of failure**.
- It is not very agile, because all services depend on the bus, and changes to it must often be coordinated between teams.
- Services often share databases, which makes them less independent.

## 4. Explain what does the microservices software architecture consist of and its advantages and disadvantages regarding system integration, including database scaling

**Svar:**

Microservices architecture splits an application into **small, independent services**, each responsible for one business area. It builds on ideas from SOA but removes the central, intelligent bus. The logic is placed in the services instead.

Services communicate in two ways:

- **Synchronously**, for example through REST or gRPC, where the caller waits for a response.
- **Asynchronously**, through a message broker such as RabbitMQ. The broker only delivers the messages and contains no business logic.

An example is a web shop where users, products, orders and payments are separate services.

**Advantages**

- Each service can be developed, deployed and scaled independently.
- Loose coupling makes the system more agile than enterprise SOA.
- A failure can be limited to one service.
- Teams can choose the technology that fits each service.

**Disadvantages**

- Design, deployment, testing and monitoring become more complex.
- Communication goes over the network, so calls can be slow or fail.
- It is harder to keep data consistent across services.

**Database scaling**

Each service should own its data, and other services may only access it through the service's API or events. Our exam projects are separate applications rather than a full microservices system, but they show the idea. The SOAP API and the WebSocket API each have their own database ([application.properties, line 8](exam/soap/src/main/resources/application.properties#L8) and [application.yml, line 17](exam/websockets/src/main/resources/application.yml#L17)):

```text
SOAP:      jdbc:postgresql://localhost:5432/soap
WebSocket: jdbc:postgresql://localhost:5432/websocket_chat
```

The databases run on the same PostgreSQL server here. To scale them separately, they would need their own servers. Our gRPC and SSE projects do the opposite and share the database `grpc_chat`, which makes them more tightly coupled.

- **Advantage:** each database can be scaled separately, and each service can use the type of database that fits it best.
- **Disadvantage:** data must sometimes be duplicated between services. The copies are updated through events, so they can be out of date for a short time. This is called **eventual consistency**.

## 5. Explain what does the serverless software architecture consist of and its advantages and disadvantages regarding system integration

**Svar:**

In serverless architecture, a cloud provider runs and scales the servers for you. There are still servers, but you do not manage them yourself. You typically pay for what you use, so it suits systems with unpredictable or uneven traffic.

There are two main types:

- **Function as a Service (FaaS):** you write small functions that the provider runs when an **event** happens, such as an HTTP request, a new message in a queue or an uploaded file. Examples are AWS Lambda and Azure Functions. The functions are normally **stateless**, so data must be saved elsewhere, for example in a database.
- **Backend as a Service (BaaS):** you use ready-made cloud services for common backend tasks, such as authentication, storage or databases, and focus on your own business logic. Examples are Firebase and Auth0.

The two are often combined. For example, a function can handle an order while a BaaS service handles the login.

**Advantages**

- Scales automatically with the traffic, often down to zero when there is none.
- Less infrastructure to maintain.
- Quick to add and try new functionality, because functions can be deployed separately.
- Easy to integrate with the provider's other services, because events can trigger functions directly.

**Disadvantages**

- **Price:** it can become expensive with high and constant traffic, and the cost can be hard to predict.
- **Cold starts:** when a function has not been used for a while, or when more instances are needed, a new instance must start first. This makes the response slower.
- **Complexity:** many small functions and events can be difficult to set up, test and debug.
- **Vendor lock-in:** the solution often depends on one provider's services, which makes it hard to move.
- **Limits:** functions often have a maximum running time, so they are not suited to long-running tasks.

## 6. Explain what does the P2P software architecture consist of and its advantages and disadvantages regarding system integration

**Svar:**

In peer-to-peer (P2P) architecture, the computers in the network, called **peers** or **nodes**, communicate directly with each other. In client-server, a client asks a central server. In P2P, each node can act as both client and server.

There are two main types:

- **Pure P2P:** there is no central server at all.
- **Hybrid P2P:** a central server helps with certain tasks, such as finding other nodes, but the data is exchanged directly between the nodes.

Typical examples are file sharing with BitTorrent and blockchains such as Bitcoin.

**Advantages**

- Cost-effective, because there is little or no central server to pay for and maintain.
- Scales well, because each new node also adds resources.
- Good for sharing resources such as storage, bandwidth and CPU.
- No single point of failure in pure P2P. If one node fails, the others can continue.

**Disadvantages**

- **Security:** it is harder to know which nodes can be trusted, and harmful data can be spread.
- **Lack of central control:** it is difficult to manage access, monitor the system and update all nodes.
- **Unstable availability:** nodes can join and leave at any time.
- **Data consistency:** it is difficult to ensure that all nodes have the same data.
- **Integration:** nodes must be able to find each other and use the same protocol, and there is no central place for other systems to connect to.

## 7. Explain the layered application pattern in regard to system integration, including potential applications

**Svar:**

The layered pattern splits the code into layers with different responsibilities. N-tier is about where the parts are *deployed*, while the layered pattern is about how the *code* is organised. All layers can therefore run in the same application.

Typical layers are:

1. **Presentation:** the user interface or API.
2. **Business:** business logic and rules.
3. **Integration / data access:** communication with databases and external systems, for example through REST or SOAP.
4. **Data:** the database itself.

Each layer normally only calls the layer below it.

Our gRPC API uses this pattern. The layers are connected in [ServerApplication.java, lines 52-59](exam/gRPC/src/main/java/p0_bootstrap/ServerApplication.java#L52-L59):

```java
DatabaseConfig database = new DatabaseConfig();
ChatRoomRepository rooms = new ChatRoomRepository(database);
MessageRepository messages = new MessageRepository(database);
ChatController controller = new ChatController(rooms, messages);
return new ChatGrpcService(controller);
```

**Regarding system integration**

Code for external systems can be kept in its own layer, so the rest of the application does not need to know the details of the integration.

**Advantages**

- Simple, well known and easy to understand.
- Clear separation of responsibilities.

**Disadvantages**

- The business layer depends on the data layer, so changes to the database or an integration can affect the business logic.
- It can be too heavy for simple applications, where some layers only pass calls on.

**Potential applications**

Traditional business systems, such as an internal banking system. The presentation layer is a GUI for employees, the business layer contains the rules for accounts and loans, the integration layer calls other systems through REST or SOAP, and the data layer stores the data.

## 8. Explain the onion application pattern in regard to system integration, including potential applications

**Svar:**

The onion pattern organises the code in circles around the **domain model**. From the inside out, the layers are:

1. **Domain model:** the central business objects and their rules.
2. **Domain services:** business logic that involves several domain objects.
3. **Application services:** the use cases of the application, such as "create an order".
4. **Infrastructure and UI:** databases, external systems, APIs and the user interface.

The most important rule is that **dependencies always point inwards**. The outer layers know the inner layers, but the inner layers know nothing about the outer ones.

This is possible through **dependency inversion**. For example, an inner layer defines an interface called `OrderRepository`, and the infrastructure layer implements it with a specific database.

**Regarding system integration**

All integrations are placed in the outer layer. A database or an external API can therefore be replaced without changing the business logic.

**Advantages**

- The business logic is independent of databases, frameworks and external systems.
- Easy to test, because external systems can be replaced with test versions.
- Easier to maintain when the business rules are complex.

**Disadvantages**

- It requires a lot of code, such as interfaces and mapping between objects, which is often too much for smaller applications.
- It takes longer to learn and set up than the layered pattern.

**Potential applications**

Systems with complex and strict business rules, such as:

- **Healthcare systems** with sensitive data and strict rules.
- **Supply chain management**, where the same core rules are used with many external systems.

## 9. Explain the hexagonal application pattern in regard to system integration, including potential applications

**Svar:**

The hexagonal pattern, also called **ports and adapters**, places the business logic in the middle and separates it from all external systems. The business logic should not need to know how a database or an external API works.

- **Port:** an interface that describes how the application and the outside world communicate. It belongs to the application.
- **Adapter:** the code that connects a port to a specific technology, such as REST, gRPC or PostgreSQL.

There are two sides:

- **Driving side (inbound):** something that calls the application, such as a user interface or a REST controller.
- **Driven side (outbound):** something the application calls, such as a database or an external API.

**Regarding system integration**

Each external system gets its own adapter. If an external API changes or is replaced, normally only the adapter has to change.

**Advantages**

- Loose coupling between the business logic and external systems.
- Easy to add or replace integrations.
- Easy to test, because an adapter can be replaced with a test version.

**Disadvantages**

- More interfaces, adapters and mapping, which can be too much for small applications.
- It only organises the code inside an application. The application can still become a large monolith if it is not split up.

**Potential applications**

Systems with many external integrations, such as a **travel booking system** that uses APIs from airlines, airports and hotels. The application can define one port for searching flights, and each airline gets its own adapter.

**Compared to onion:** both patterns protect the business logic from external systems. Onion describes the layers inside the application, while hexagonal focuses on the ports and adapters around it.
