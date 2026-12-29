package com.mars.ticket.entity;

public class Tam {
    String tam;
    String tamB;

    public String getTam() {
        return tam;
    }

    public void setTam(String tam) {
        this.tam = tam;
    }

    public String getTamB() {
        return tamB;
    }

    public void setTamB(String tamB) {
        this.tamB = tamB;
    }

    @Override
    public String toString() {
        return "Tam{" +
                "tam='" + tam + '\'' +
                ", tamB='" + tamB + '\'' +
                '}';
    }
}
