package app.grpc.chat.p8_web;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

@Controller
public class MessageDemoController {
    private static final int MAX_MESSAGE_LENGTH = 2000;
    private static final int MAX_MESSAGES = 100;
    private final Deque<DemoMessage> messages = new ArrayDeque<>();

    @GetMapping("/")
    public String index() {
        return "index";
    }

    @GetMapping("/api/messages")
    @ResponseBody
    public synchronized List<DemoMessage> getMessages() {
        return List.copyOf(messages);
    }

    @PostMapping("/api/messages")
    @ResponseBody
    @ResponseStatus(HttpStatus.CREATED)
    public synchronized DemoMessage addMessage(@RequestBody CreateMessageRequest request) {
        if (request == null
                || request.content() == null
                || request.content().isBlank()
                || request.content().length() > MAX_MESSAGE_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Beskeden skal være mellem 1 og 2000 tegn");
        }

        DemoMessage message = new DemoMessage(request.content());
        if (messages.size() == MAX_MESSAGES) {
            messages.removeFirst();
        }
        messages.addLast(message);
        return message;
    }

    public record CreateMessageRequest(String content) {
    }

    public record DemoMessage(String content) {
    }
}
