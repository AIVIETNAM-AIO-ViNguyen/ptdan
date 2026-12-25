package com.example.vinguyen.model;

import jakarta.persistence.*;

@Entity
@Table(name = "universities", indexes = {
    @Index(name = "idx_universities_code", columnList = "code", unique = true)
})
public class University {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String code;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "short_name", nullable = false, length = 60)
    private String shortName;

    @Column(name = "email_domain", length = 80)
    private String emailDomain;

    @Column(length = 200)
    private String address;

    public University() {}

    public University(String code, String name, String shortName, String emailDomain, String address) {
        this.code = code;
        this.name = name;
        this.shortName = shortName;
        this.emailDomain = emailDomain;
        this.address = address;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getShortName() { return shortName; }
    public void setShortName(String shortName) { this.shortName = shortName; }
    public String getEmailDomain() { return emailDomain; }
    public void setEmailDomain(String emailDomain) { this.emailDomain = emailDomain; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
}
