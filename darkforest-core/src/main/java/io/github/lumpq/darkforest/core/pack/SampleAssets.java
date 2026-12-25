package io.github.lumpq.darkforest.core.pack;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/** /darkforest pack sample: 바로 테스트할 수 있는 예제 이미지를 만든다 (이미 있는 파일은 건드리지 않음) */
final class SampleAssets {
    private SampleAssets() {}

    /** 새로 만든 파일의 pack/ 기준 경로 목록 */
    static List<String> create(Path packDir) throws IOException {
        List<String> created = new ArrayList<>();
        write(packDir, "ui/enhance/classic.png", classicGui(), created);
        write(packDir, "item/enhance/enhance_stone.png", stone(), created);
        write(packDir, "icon/enhance/star.png", star(), created);
        return created;
    }

    private static void write(Path packDir, String rel, BufferedImage img, List<String> created) throws IOException {
        File f = packDir.resolve(rel).toFile();
        if (f.exists()) return;
        Files.createDirectories(f.toPath().getParent());
        ImageIO.write(img, "png", f);
        created.add(rel);
    }

    /**
     * 176x168 (3줄 상자 크기) 바닐라 풍 GUI 배경: 패널 + 가운데 열 슬롯 3개(4번 안내 / 13번 강화 칸(금색 테두리) / 22번 모루) + 플레이어 인벤토리
     * (gui.design 을 켤 때는 gui.filler 를 꺼야 배경이 유리판에 가려지지 않습니다)
     */
    private static BufferedImage classicGui() {
        int w = 176, h = 168;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        // 패널: 검은 외곽선(모서리 투명) + 위/왼쪽 흰색 2px + 아래/오른쪽 회색 2px
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                boolean corner = (x == 0 || x == w - 1) && (y == 0 || y == h - 1);
                if (!corner) img.setRGB(x, y, argb(0x000000));
            }
        }
        for (int y = 1; y < h - 1; y++) {
            for (int x = 1; x < w - 1; x++) {
                boolean tl = x <= 2 || y <= 2;
                boolean br = x >= w - 3 || y >= h - 3;
                img.setRGB(x, y, argb(tl && br ? 0xC6C6C6 : tl ? 0xFFFFFF : br ? 0x555555 : 0xC6C6C6));
            }
        }
        inset(img);
        slot(img, 79, 17);
        slot(img, 79, 35);
        slot(img, 79, 53);

        // 강화 칸 강조: 금색 테두리(20x20)
        for (int i = 0; i < 20; i++) {
            img.setRGB(78 + i, 34, argb(0xE8A400));
            img.setRGB(78 + i, 53, argb(0xE8A400));
            img.setRGB(78, 34 + i, argb(0xE8A400));
            img.setRGB(97, 34 + i, argb(0xE8A400));
        }
        for (int[] c : new int[][]{{78, 34}, {97, 34}, {78, 53}, {97, 53}}) img.setRGB(c[0], c[1], argb(0xFFE066));

        // 강화 칸을 가리키는 작은 화살표
        int[][] arrow = {{-2, 1}, {-1, 2}, {0, 3}, {1, 2}, {2, 1}};
        for (int[] a : arrow) {
            for (int k = 0; k < a[1]; k++) {
                img.setRGB(66 + k, 43 + a[0], argb(0x6B6B6B));
                img.setRGB(109 - k, 43 + a[0], argb(0x6B6B6B));
            }
        }

        // 플레이어 인벤토리 (바닐라 상자 GUI 와 같은 위치)
        for (int r = 0; r < 3; r++) for (int c = 0; c < 9; c++) slot(img, 7 + c * 18, 84 + r * 18);
        for (int c = 0; c < 9; c++) slot(img, 7 + c * 18, 142);
        return img;
    }

    private static void slot(BufferedImage img, int x, int y) {
        for (int dy = 0; dy < 18; dy++) {
            for (int dx = 0; dx < 18; dx++) {
                int c;
                if ((dx == 17 && dy == 0) || (dx == 0 && dy == 17)) c = 0x8B8B8B;
                else if (dx == 0 || dy == 0) c = 0x373737;
                else if (dx == 17 || dy == 17) c = 0xFFFFFF;
                else c = 0x8B8B8B;
                img.setRGB(x + dx, y + dy, argb(c));
            }
        }
    }

    /** 움푹 들어간 패널: 위/왼쪽 어두움, 아래/오른쪽 밝음 (x1, y1 포함) */
    private static void inset(BufferedImage img) {
        for (int y = 14; y <= 73; y++) {
            for (int x = 61; x <= 114; x++) {
                int c;
                if ((x == 114 && y == 14) || (x == 61 && y == 73)) c = 0xB8B8B8;
                else if (y == 14 || x == 61) c = 0x555555;
                else if (y == 73 || x == 114) c = 0xFFFFFF;
                else c = 0xB8B8B8;
                img.setRGB(x, y, argb(c));
            }
        }
    }

    private static int argb(int rgb) { return 0xFF000000 | rgb; }

    private static BufferedImage stone() {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double d = Math.abs(x - 7.5) + Math.abs(y - 7.5);
                if (d <= 7.5) img.setRGB(x, y, d > 6 ? 0xFF1B6F8F : 0xFF4FD0F0 - ((int) (d * 6) << 8));
            }
        }
        return img;
    }

    private static BufferedImage star() {
        BufferedImage img = new BufferedImage(9, 9, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 9; i++) {
            img.setRGB(4, i, 0xFFFFD700);
            img.setRGB(i, 4, 0xFFFFD700);
        }
        for (int i = 2; i < 7; i++) {
            img.setRGB(i, i, 0xFFFFB400);
            img.setRGB(i, 8 - i, 0xFFFFB400);
        }
        return img;
    }
}