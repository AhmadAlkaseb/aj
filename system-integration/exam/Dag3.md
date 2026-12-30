# Dag 3 – Eksamensspørgsmål

# Teoretiske spørgsmål

## 15. Explain the differences between and normal use cases for TCP, UDP, and QUIC

**Svar:**

All three are transport protocols, which means they move data between two computers. The main difference is how they balance **reliability** against **speed**.

- **TCP** creates a connection with a handshake before data is sent. It guarantees that data arrives, and in the right order. Lost packets are sent again.
- **UDP** has no connection and no guarantees. It just sends packets, which can be lost or arrive in the wrong order. This gives very little overhead.
- **QUIC** is built on top of UDP but adds reliability itself. It has encryption (TLS 1.3) built in and can carry many independent streams over one connection.

|                   | TCP                              | UDP                         | QUIC                                 |
| ----------------- | -------------------------------- | --------------------------- | ------------------------------------ |
| Connection        | Yes                              | No                          | Yes                                  |
| Reliable          | Yes                              | No                          | Yes                                  |
| Order             | All data in order                | No guarantee                | In order within each stream          |
| Encryption        | Added separately with TLS        | Added separately, e.g. DTLS | Always, TLS 1.3 is built in          |
| Setup before data | 1 round trip, plus 1 for TLS 1.3 | None                        | 1 round trip, or 0 when reconnecting |

**Head-of-line blocking**

TCP sees everything as one ordered stream of bytes. If one packet is lost, all data after it must wait. In QUIC, a lost packet only blocks the streams whose data was in that packet.

QUIC also identifies a connection by an ID instead of by IP address and port. The connection can therefore survive a switch from Wi-Fi to mobile data.

**Normal use cases**

- **TCP:** when all data must arrive correctly, such as HTTP/1.1 and HTTP/2, databases, email and file transfer. Our services use TCP when they connect to PostgreSQL.
- **UDP:** when speed matters more than losing a packet, such as live video, voice calls, online games and DNS lookups.
- **QUIC:** HTTP/3, and especially websites and apps on mobile or unstable networks.

## 16. Explain the differences between HTTP/1.1, HTTP/2, and HTTP/3

**Svar:**

The three versions have the same methods, status codes and headers. The difference is **how the messages are sent over the network**.

|                         | HTTP/1.1                  | HTTP/2                            | HTTP/3                      |
| ----------------------- | ------------------------- | --------------------------------- | --------------------------- |
| Transport               | TCP                       | TCP                               | QUIC (over UDP)             |
| Format                  | Text                      | Binary frames                     | Binary frames               |
| Requests per connection | One at a time in practice | Many at once (multiplexing)       | Many at once (multiplexing) |
| Header compression      | No                        | Yes, HPACK                        | Yes, QPACK                  |
| Head-of-line blocking   | Yes, in HTTP and TCP      | Only in TCP                       | Not between streams         |
| Encryption              | Optional                  | Optional, but browsers require it | Always                      |

**HTTP/1.1** can reuse a connection (keep-alive), but a response must be finished before the next one can be sent. Browsers therefore open several connections, typically up to six per host.

**HTTP/2** splits messages into binary frames that belong to numbered **streams**. Many requests and responses can share one connection at the same time. However, a lost TCP packet still stops all the streams.

**HTTP/3** solves this by replacing TCP with QUIC. The streams are independent, and the connection is set up faster.

**Use in our projects**

- Our SOAP API answers with HTTP/1.1.
- Our gRPC API uses HTTP/2, because gRPC needs its streams for streaming RPCs.

## 17. What is idempotency in HTTP? What HTTP verbs does it affect? What strategies are there to address this issue?

**Svar:**

A request is **idempotent** if sending it several times has the same intended effect on the server as sending it once. It is about the state on the server, not about getting the same response. For example, the first `DELETE` can return `204` and the second `404`, but the resource is deleted in both cases.

**Why it matters**

If a client gets a timeout, it does not know whether the request was processed. It can safely retry an idempotent request. If it retries a `POST`, it could create two orders or charge the customer twice.

**HTTP verbs**

| Verb                           | Safe (only reads) | Idempotent               |
| ------------------------------ | ----------------- | ------------------------ |
| `GET`, `HEAD`, `OPTIONS` | Yes               | Yes                      |
| `PUT`                        | No                | Yes                      |
| `DELETE`                     | No                | Yes                      |
| `POST`                       | No                | **No**             |
| `PATCH`                      | No                | **Not guaranteed** |

`PATCH` depends on the content: "set the price to 100" gives the same result every time, while "add 10 to the price" does not. The problem therefore mainly affects `POST` and `PATCH`.

**Strategies**

- **Idempotency key:** the client sends a unique key with the request and uses the same key when retrying. The server saves the key and the response, and returns the saved response if it sees the key again.
- **Unique constraints in the database:** the database rejects or ignores a duplicate.
- **Use `PUT` with an ID chosen by the client:** a retry then writes to the same resource instead of creating a new one.
- **Conditional requests:** the client sends the resource's `ETag` in `If-Match`. If the resource has changed since, the server returns `412 Precondition Failed`.

**Examples from our REST API**

- **`PUT` is idempotent:** `update` sets the title and category to the values in the request ([BookDAO.java, lines 78-79](exam/restful/src/main/java/p2_dao/BookDAO.java#L78-L79)). Sending the same request twice gives the same book.
- **`DELETE` is idempotent:** the first call returns `204`, and the next returns `404` because the book is already gone ([BookController.java, lines 106-110](exam/restful/src/main/java/p3_controller/BookController.java#L106-L110)).
- **`POST` is not idempotent:** each call creates a new book with a new ID ([BookController.java, lines 62-70](exam/restful/src/main/java/p3_controller/BookController.java#L62-L70)). We do not use an idempotency key, so a retry can create the same book twice.

**Example of a strategy: unique constraint**

Our gRPC API is not a REST API, but it has the same problem when a client retries `CreateRoom`. The room name must be unique in the database ([compose.yaml, line 86](exam/compose.yaml#L86)):

```sql
name VARCHAR(100) NOT NULL UNIQUE,
```

A retry therefore cannot create a duplicate room. The database rejects it, and the client gets `ALREADY_EXISTS` ([ChatGrpcService.java, lines 55-62](exam/gRPC/src/main/java/p4_grpc/ChatGrpcService.java#L55-L62)):

```java
Status status = "23505".equals(exception.getSQLState())
        ? Status.ALREADY_EXISTS.withDescription("A chat room with that name already exists")
        : Status.INTERNAL.withDescription("Could not create chat room");
```

## 20. Explain what does a SOAP API consist of, including typical use cases, advantages and disadvantages

**Svar:**

SOAP is a **protocol** for exchanging structured messages in XML. The client calls operations on the server, such as `createProduct`, instead of working with resources as in REST.

**A SOAP API consists of**

1. **SOAP messages:** XML documents with a fixed structure:
   - `Envelope`: the outer element, which marks the XML as a SOAP message.
   - `Header`: optional information, such as security.
   - `Body`: the request or the response.
   - `Fault`: placed inside `Body` if an error happens.
2. **WSDL:** the contract that describes operations, messages and the address.
3. **XSD (XML Schema):** the datatypes used in the messages.
4. **A transport protocol:** usually HTTP, but SOAP can also use others, such as SMTP or message queues.

Over HTTP, requests are normally sent with `POST` to one single endpoint. Ours is `/services/products`, and the content of `Body` decides which operation is called.

**Typical use cases**

- Banking, insurance and payment systems.
- Public authorities and healthcare.
- Integration with older enterprise systems, often through an ESB.

**Advantages**

- **Strict contract:** the WSDL describes exactly what can be sent and received.
- **Code generation:** client code can be generated from the WSDL in many languages.
- **Extra standards:** for example WS-Security, which can sign and encrypt the message itself, and WS-ReliableMessaging.
- **Standardised errors** through faults.
- **Independent of the transport protocol.**

**Disadvantages**

- XML makes messages large and slower to process than JSON or Protobuf.
- More complex to learn and work with than REST.
- Tight coupling to the contract, so changes to the WSDL often require the clients to be updated.
- Difficult to use directly from a browser, and HTTP caching does not work well because everything is sent with `POST`.

## 21. How is a SOAP API's syntax specified?

**Svar:**

The syntax is specified in three places, all based on XML:

**1. The SOAP standard** decides the structure of every message. This is a request to our API ([products.http, lines 45-49](exam/soap/products.http#L45-L49)), here with the ID filled in:

```xml
<s:Envelope xmlns:s="http://www.w3.org/2003/05/soap-envelope" xmlns:p="urn:products">
  <s:Body>
    <p:getProduct><id>51</id></p:getProduct>
  </s:Body>
</s:Envelope>
```

The namespace on `Envelope` shows the version. Ours is SOAP 1.2, which uses the content type `application/soap+xml`. SOAP 1.1 uses a different namespace and `text/xml`.

**2. WSDL (Web Services Description Language)** decides which operations this specific API has, and which messages they use:

```xml
<wsdl:operation name="createProduct">
  <wsdl:input message="tns:createProduct" name="createProduct"/>
  <wsdl:output message="tns:createProductResponse" name="createProductResponse"/>
  <wsdl:fault message="tns:ValidationFault" name="ValidationFault"/>
</wsdl:operation>
```

**3. XSD (XML Schema)** decides the fields and datatypes in the messages. In our API it is placed inside the WSDL's `types` section:

```xml
<xs:complexType name="Product">
  <xs:sequence>
    <xs:element name="id" type="xs:int"/>
    <xs:element minOccurs="0" name="name" type="xs:string"/>
    <xs:element name="price" type="xs:double"/>
  </xs:sequence>
</xs:complexType>
```

`sequence` means the fields must come in this order, and `minOccurs="0"` means the field may be left out.

**Compared to gRPC:** WSDL and XSD have the same role as the `.proto` file. They are the contract between client and server.

## 22. How do SOAP APIs handle errors?

**Svar:**

SOAP APIs return errors as a **SOAP Fault**, a standard element placed inside `Body` instead of the normal response. In SOAP 1.2 it consists of:

- **Code** (required): who caused the error. The most common are `Sender` (the client's request is wrong) and `Receiver` (the server could not process it).
- **Reason** (required): an explanation that people can read.
- **Detail** (optional): the API's own data about the error.
- **Node** and **Role** (optional): where in the message chain the error happened.

SOAP 1.1 uses other names: `faultcode`, `faultstring`, `faultactor` and `detail`.

This is a real fault from our API, when a product does not exist:

```xml
<soap:Fault>
  <soap:Code><soap:Value>soap:Receiver</soap:Value></soap:Code>
  <soap:Reason>
    <soap:Text xml:lang="en">Produktet findes ikke.</soap:Text>
  </soap:Reason>
  <soap:Detail>
    <ns2:ProductNotFoundFault xmlns:ns2="urn:products">
      <productId>2147483647</productId>
    </ns2:ProductNotFoundFault>
  </soap:Detail>
</soap:Fault>
```

**Two types of faults**

- **Declared faults** are listed in the WSDL, so the client knows they can happen. Ours are `ValidationFault` and `ProductNotFoundFault`.
- **Undeclared faults** are other errors, such as a call to an operation that does not exist.

**Compared to REST:** REST uses HTTP status codes such as `400` and `404` to describe the error. In SOAP, the error is described in the fault, and the HTTP status is less important. Our declared faults are all returned with HTTP `500`, so the client must read the fault to know what went wrong.

# Praktiske spørgsmål

## Explain how is the SOAP API's WSDL file created (show in code)

**Svar:**

We use the **code-first** approach. We do not write the WSDL by hand. **Apache CXF** generates it from our Java classes and annotations when the application runs.

**1. The service:** `@WebService` in [ProductSoapService.java, lines 12-32](exam/soap/src/main/java/p3_controller/ProductSoapService.java#L12-L32) makes the class a SOAP service, and `@WebMethod` marks its operations:

```java
@WebService(serviceName = "ProductService", targetNamespace = "urn:products")
public class ProductSoapService {
    // ...
    @WebMethod
    public Product createProduct(@WebParam(name = "name") String name,
                                 @WebParam(name = "price") double price) throws ValidationFault {
```

**2. The datatypes:** JAXB annotations in [Product.java, lines 5-10](exam/soap/src/main/java/p1_persistence/model/Product.java#L5-L10) decide how the class is described in the XML schema:

```java
@XmlAccessorType(XmlAccessType.FIELD)
@XmlType(name = "Product", propOrder = {"id", "name", "price"})
public class Product {
```

**3. The faults:** `@WebFault` in [ValidationFault.java, line 6](exam/soap/src/main/java/p4_fault/ValidationFault.java#L6) names the error, and `throws` on the method adds it to the operation in the WSDL.

**4. The endpoint:** The service is published in [Main.java, lines 24-36](exam/soap/src/main/java/Main.java#L24-L36):

```java
EndpointImpl endpoint = new EndpointImpl(bus, service);
endpoint.setBindingUri(SOAPBinding.SOAP12HTTP_BINDING);
endpoint.publish("/products");
```

The path `/services` comes from `cxf.path` in [application.properties](exam/soap/src/main/resources/application.properties). The WSDL can therefore be seen at `http://localhost:8081/services/products?wsdl`.

**How Java becomes WSDL**

| Java                          | WSDL                                     |
| ----------------------------- | ---------------------------------------- |
| `serviceName`               | `<wsdl:service name="ProductService">` |
| `@WebMethod`                | `<wsdl:operation>`                     |
| `@WebParam(name = "price")` | `<xs:element name="price">`            |
| `Product`                   | `<xs:complexType name="Product">`      |
| `throws ValidationFault`    | `<wsdl:fault name="ValidationFault">`  |
| `SOAP12HTTP_BINDING`        | `<soap12:binding>`                     |

The alternative is **contract-first**, where the WSDL is written first and the Java code is generated from it. Code-first is faster to develop, but a change in the Java code can change the contract by accident.

## Explain the structure of the SOAP API's WSDL file

**Svar:**

The outer element is `<wsdl:definitions>`, which contains the service's name and namespace, `urn:products`. Inside it there are five main parts. The first three describe **what** the API can do, and the last two describe **how** and **where** it is called.

**1. `types`: the data.** An XML schema with all elements and datatypes, such as `Product`:

```xml
<xs:complexType name="Product">
  <xs:sequence>
    <xs:element name="id" type="xs:int"/>
    <xs:element minOccurs="0" name="name" type="xs:string"/>
    <xs:element name="price" type="xs:double"/>
  </xs:sequence>
</xs:complexType>
```

**2. `message`: the messages.** Each request, response and fault gets a name and points to an element in `types`:

```xml
<wsdl:message name="createProduct">
  <wsdl:part element="tns:createProduct" name="parameters"/>
</wsdl:message>
```

**3. `portType`: the operations.** It works like an interface. Each operation has an `input`, an `output` and possible `fault`s:

```xml
<wsdl:portType name="ProductSoapService">
  <wsdl:operation name="createProduct">
    <wsdl:input message="tns:createProduct" name="createProduct"/>
    <wsdl:output message="tns:createProductResponse" name="createProductResponse"/>
    <wsdl:fault message="tns:ValidationFault" name="ValidationFault"/>
  </wsdl:operation>
```

Our four operations are `createProduct`, `getProduct`, `updateProduct` and `listProducts`.

**4. `binding`: the format.** It connects the operations to SOAP 1.2 over HTTP:

```xml
<soap12:binding style="document" transport="http://schemas.xmlsoap.org/soap/http"/>
```

`document` together with `use="literal"` means the content of `Body` is XML that follows the schema directly.

**5. `service`: the address.** It contains a `port`, which connects the binding to a URL:

```xml
<wsdl:service name="ProductService">
  <wsdl:port binding="tns:ProductServiceSoapBinding" name="ProductSoapServicePort">
    <soap12:address location="http://localhost:8081/services/products"/>
  </wsdl:port>
</wsdl:service>
```

**How the parts are connected:** `service` → `binding` → `portType` → `message` → `types`.

These are WSDL 1.1 names. In WSDL 2.0, `portType` is called `interface` and `port` is called `endpoint`. The whole WSDL is also explained as a comment in [Main.java, lines 48-474](exam/soap/src/main/java/Main.java#L48-L474).

## Explain how SOAP API security has been taken care of via faults (show in code)

**Svar:**

The API checks all input **before** it reaches the database. If the input is invalid, a fault is thrown, and the operation stops.

**1. Validation:** [ProductSoapService.java, lines 44-59](exam/soap/src/main/java/p3_controller/ProductSoapService.java#L44-L59) checks the ID, name and price:

```java
if (name == null || name.isBlank() || name.strip().length() > 100)
    throw invalid("name", "Navn skal indeholde 1-100 tegn.");

// Afviser markup for at begrænse XSS-forsøg
if (name.contains("<") || name.contains(">") || name.chars().anyMatch(Character::isISOControl))
    throw invalid("name", "Navn må ikke indeholde markup eller kontroltegn.");
```

A name with `<script>` is therefore rejected and never saved, which limits **stored XSS**.

**2. The fault:** [ValidationFault.java, lines 6-23](exam/soap/src/main/java/p4_fault/ValidationFault.java#L6-L23) is an exception that CXF converts to a SOAP Fault:

```java
@WebFault(name = "ValidationFault", targetNamespace = "urn:products")
public class ValidationFault extends Exception {
    private final Detail faultInfo;
```

The message becomes `Reason`, and `faultInfo` becomes `Detail`.

**3. No unnecessary information:** The two faults only contain what the client needs: the name of the field, or the ID that was not found. They do not contain SQL, table names or stack traces, which could help an attacker.

| Fault                    | Used when                           | Detail        |
| ------------------------ | ----------------------------------- | ------------- |
| `ValidationFault`      | ID, name or price is invalid        | `field`     |
| `ProductNotFoundFault` | The ID is valid, but does not exist | `productId` |

**Security that is not handled by faults**

- **SQL injection** is prevented by parameters (`?`) in [ProductRepository.java, lines 24-28](exam/soap/src/main/java/p2_dao/ProductRepository.java#L24-L28). The input is treated as data and not as SQL.
- **CSRF** is stopped by Spring Security before the call reaches the SOAP service. The client gets HTTP `403` with an empty body, not a SOAP Fault ([CsrfProtection.java, lines 14-22](exam/soap/src/main/java/p5_security/csrf/CsrfProtection.java#L14-L22)).
- **Login** is not implemented. All calls are allowed without a user ([SecurityConfig.java, line 17](exam/soap/src/main/java/p5_security/SecurityConfig.java#L17)), but the server only accepts connections from the same computer.

**Possible improvement:** our faults have the code `Receiver`, although invalid input is the client's mistake. `Sender` would be more correct.

## Run the SOAP API tests and explain request and response messages

**Svar:**

Our tests are HTTP requests in [products.http](exam/soap/products.http), which are run manually in the editor. There are no automated tests.

**How to run them**

1. Start the database from the `exam` folder: `docker compose up -d postgres`
2. Start the API from the `exam/soap` folder: `mvn spring-boot:run`
3. Open `products.http` and send the requests from the top. The products are reset to 50 examples each time the API starts.

| Request              | Expected result                        |
| -------------------- | -------------------------------------- |
| 1. Get the WSDL      | `200` and the contract               |
| 2. Get a CSRF token  | `200` and a token in JSON            |
| 3. `createProduct` | `200` and the new product with an ID |
| 4. `getProduct`    | `200` and the same product           |
| 5. `updateProduct` | `200` and the new name and price     |
| 6. `listProducts`  | `200` and all products               |

**A successful call: `createProduct`**

Request:

```http
POST http://localhost:8081/services/products
Content-Type: application/soap+xml; charset=utf-8
X-CSRF-TOKEN: {{csrfToken}}

<s:Envelope xmlns:s="http://www.w3.org/2003/05/soap-envelope" xmlns:p="urn:products">
  <s:Body>
    <p:createProduct>
      <name>Håndsæbe</name>
      <price>24.95</price>
    </p:createProduct>
  </s:Body>
</s:Envelope>
```

- `Content-Type` shows that it is SOAP 1.2.
- `X-CSRF-TOKEN` is the token from request 2. It belongs to the session, so the session cookie must be sent too.
- `createProduct` is the operation, and `name` and `price` are its parameters.

Response, HTTP `200`:

```xml
<soap:Envelope xmlns:soap="http://www.w3.org/2003/05/soap-envelope">
  <soap:Body>
    <ns2:createProductResponse xmlns:ns2="urn:products">
      <return><id>51</id><name>Håndsæbe</name><price>24.95</price></return>
    </ns2:createProductResponse>
  </soap:Body>
</soap:Envelope>
```

The response element has the operation's name plus `Response`, and `return` contains the Java method's return value. The ID is 51 because there are already 50 products. The prefixes `s`/`soap` and `p`/`ns2` are different, but they point to the same namespaces, so they mean the same.

**A failed call: price is `-10.00`**

Response, HTTP `500`:

```xml
<soap:Envelope xmlns:soap="http://www.w3.org/2003/05/soap-envelope">
  <soap:Body>
    <soap:Fault>
      <soap:Code><soap:Value>soap:Receiver</soap:Value></soap:Code>
      <soap:Reason>
        <soap:Text xml:lang="en">Pris skal være 0-99999999.99 med højst to decimaler.</soap:Text>
      </soap:Reason>
      <soap:Detail>
        <ns2:ValidationFault xmlns:ns2="urn:products"><field>price</field></ns2:ValidationFault>
      </soap:Detail>
    </soap:Fault>
  </soap:Body>
</soap:Envelope>
```

`Body` now contains a `Fault` instead of a response. `Reason` explains the error, and `Detail` shows that the problem is the field `price`. No product is created.

**Other errors that can be shown**

| Change in the request                             | Result                                                 |
| ------------------------------------------------- | ------------------------------------------------------ |
| Name is `&lt;script&gt;alert(1)&lt;/script&gt;` | `500` with `ValidationFault`, field `name`       |
| `getProduct` with ID `2147483647`             | `500` with `ProductNotFoundFault`                  |
| Name is `Robert'); DROP TABLE products;--`      | `200`. It is saved as normal text and not run as SQL |
| CSRF token is `123`                             | `403` with an empty body                             |
