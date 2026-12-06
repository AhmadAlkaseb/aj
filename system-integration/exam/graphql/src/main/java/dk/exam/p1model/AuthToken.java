package dk.exam.p1model;

import jakarta.persistence.*;

@Entity
@Table(name = "auth_tokens")
public class AuthToken {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;
    private String tokenHash;
    private int userId;
    private java.time.Instant expiresAt;

    protected AuthToken() {}

    public AuthToken(String tokenHash, int userId, java.time.Instant expiresAt) {
        this.tokenHash = tokenHash;
        this.userId = userId;
        this.expiresAt = expiresAt;
    }
    
    public int getId() { return id; }
    public String getTokenHash() { return tokenHash; }
    public int getUserId() { return userId; }
    public java.time.Instant getExpiresAt() { return expiresAt; }
}
