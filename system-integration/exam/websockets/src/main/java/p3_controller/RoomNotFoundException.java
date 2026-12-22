package p3_controller;

public class RoomNotFoundException extends RuntimeException {

    public RoomNotFoundException() {
        super("Room does not exist");
    }
}
