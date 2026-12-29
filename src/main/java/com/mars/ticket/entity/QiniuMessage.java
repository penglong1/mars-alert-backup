package com.mars.ticket.entity;

public class QiniuMessage {
    String id;
    String sender_number;
    String nick_name;
    String display_name;
    String content;
    String group_number;
    String send_time;
    String created_at;
    String groupname;
    String isinner;


    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getSender_number() {
        return sender_number;
    }

    public void setSender_number(String sender_number) {
        this.sender_number = sender_number;
    }

    public String getNick_name() {
        return nick_name;
    }

    public void setNick_name(String nick_name) {
        this.nick_name = nick_name;
    }

    public String getDisplay_name() {
        return display_name;
    }

    public void setDisplay_name(String display_name) {
        this.display_name = display_name;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getGroup_number() {
        return group_number;
    }

    public void setGroup_number(String group_number) {
        this.group_number = group_number;
    }

    public String getSend_time() {
        return send_time;
    }

    public void setSend_time(String send_time) {
        this.send_time = send_time;
    }

    public String getCreated_at() {
        return created_at;
    }

    public void setCreated_at(String created_at) {
        this.created_at = created_at;
    }

    public String getGroupname() {
        return groupname;
    }

    public void setGroupname(String groupname) {
        this.groupname = groupname;
    }

    public String getIsinner() {
        return isinner;
    }

    public void setIsinner(String isinner) {
        this.isinner = isinner;
    }


    @Override
    public String toString() {
        return "QiniuMessage{" +
                "id='" + id + '\'' +
                ", sender_number='" + sender_number + '\'' +
                ", nick_name='" + nick_name + '\'' +
                ", display_name='" + display_name + '\'' +
                ", content='" + content + '\'' +
                ", group_number='" + group_number + '\'' +
                ", send_time='" + send_time + '\'' +
                ", created_at='" + created_at + '\'' +
                ", groupname='" + groupname + '\'' +
                ", isinner='" + isinner + '\'' +
                '}';
    }
}
