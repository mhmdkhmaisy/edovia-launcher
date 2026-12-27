package com.edovia.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ImagesTest {

    @Test
    void bundlesTheEdoviaIconInEverySize() {
        List<Image> icons = Images.edoviaIcons();

        assertEquals(8, icons.size());
        assertEquals(16, icons.get(0).getWidth(null));
        assertEquals(256, icons.get(icons.size() - 1).getWidth(null));
    }

    @Test
    void readsWebpPictures() throws IOException {
        BufferedImage image = Images.decode(Base64.getDecoder().decode(
                "UklGRjoAAABXRUJQVlA4IC4AAACwAQCdASoGAAQAAUAmJaACdLoABDAAAP7x3I/4DdfFtMv/vYL/3YL/3YL/WwAA"));

        assertEquals(6, image.getWidth());
        assertEquals(4, image.getHeight());
    }

    @Test
    void leavesOutOtherFilesAndHugePictures() throws IOException {
        assertNull(Images.decode("<svg onload='x'></svg>".getBytes(StandardCharsets.UTF_8)));

        ByteArrayOutputStream huge = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(8192, 4096, BufferedImage.TYPE_BYTE_BINARY), "png", huge);
        assertNull(Images.decode(huge.toByteArray()));
    }
}
