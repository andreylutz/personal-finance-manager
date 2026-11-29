package com.personalfinance.infrastructure.persistence.dto;

import java.util.List;

public final class UsersData {
    private Integer formatVersion;
    private List<UserData> users;

    public Integer getFormatVersion() {
        return formatVersion;
    }

    public void setFormatVersion(Integer formatVersion) {
        this.formatVersion = formatVersion;
    }

    public List<UserData> getUsers() {
        return users;
    }

    public void setUsers(List<UserData> users) {
        this.users = users;
    }
}
