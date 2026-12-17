package com.edovia.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Image;
import java.util.List;
import org.junit.jupiter.api.Test;

class ImagesTest {

    @Test
    void bundlesTheEdoviaIconInEverySize() {
        List<Image> icons = Images.edoviaIcons();

        assertEquals(8, icons.size());
        assertEquals(16, icons.get(0).getWidth(null));
        assertEquals(256, icons.get(icons.size() - 1).getWidth(null));
    }
}
