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
