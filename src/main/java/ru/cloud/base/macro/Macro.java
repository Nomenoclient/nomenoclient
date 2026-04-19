package ru.cloud.base.macro;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
public class Macro {
    private String name;
    private int keyCode;
    /** Текст или команда. Если начинается с '/' — отправляется как команда, иначе как чат-сообщение */
    private String message;
}
