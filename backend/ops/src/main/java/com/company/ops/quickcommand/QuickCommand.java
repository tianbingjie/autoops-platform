package com.company.ops.quickcommand;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "quick_commands", uniqueConstraints = @UniqueConstraint(columnNames = {"created_by", "name"}))
public class QuickCommand {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable=false,length=120) private String name;
    @Column(nullable=false,length=500) private String description;
    @Column(name="command_text",nullable=false,length=500) private String commandText;
    @Column(name="working_directory",nullable=false,length=500) private String workingDirectory;
    @Column(name="timeout_seconds",nullable=false) private int timeoutSeconds;
    @Column(nullable=false) private boolean shared;
    @Column(nullable=false) private boolean enabled;
    @Column(name="created_by",nullable=false,length=50) private String createdBy;
    @Version @Column(nullable=false) private long version;
    @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt;
    @Column(name="updated_at",nullable=false) private Instant updatedAt;
    protected QuickCommand() { }
    public QuickCommand(String name,String description,String command,String directory,int timeout,boolean shared,String actor){this.name=name;this.description=description;commandText=command;workingDirectory=directory;timeoutSeconds=timeout;this.shared=shared;createdBy=actor;enabled=true;}
    @PrePersist void create(){createdAt=Instant.now();updatedAt=createdAt;} @PreUpdate void update(){updatedAt=Instant.now();}
    public void setEnabled(boolean value){enabled=value;}
    public Long getId(){return id;}public String getName(){return name;}public String getDescription(){return description;}public String getCommandText(){return commandText;}public String getWorkingDirectory(){return workingDirectory;}public int getTimeoutSeconds(){return timeoutSeconds;}public boolean isShared(){return shared;}public boolean isEnabled(){return enabled;}public String getCreatedBy(){return createdBy;}public long getVersion(){return version;}public Instant getCreatedAt(){return createdAt;}public Instant getUpdatedAt(){return updatedAt;}
}
