package app.chat.p2_business;

public class RoomNotFoundException extends RuntimeException {

    public RoomNotFoundException() {
        super("Room does not exist");
    }
}
