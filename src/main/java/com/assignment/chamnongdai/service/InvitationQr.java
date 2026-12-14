package com.assignment.chamnongdai.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.qrcode.QRCodeWriter;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.Base64;
import javax.imageio.ImageIO;

public final class InvitationQr {
    private InvitationQr() {}
    public static String image(String text) {
        try {
            var matrix=new QRCodeWriter().encode(text,BarcodeFormat.QR_CODE,280,280);
            var image=new BufferedImage(280,280,BufferedImage.TYPE_BYTE_BINARY);
            for(int y=0;y<280;y++) for(int x=0;x<280;x++) image.setRGB(x,y,matrix.get(x,y)?0x000000:0xffffff);
            var png=new ByteArrayOutputStream();
            ImageIO.write(image,"png",png);
            return "data:image/png;base64,"+Base64.getEncoder().encodeToString(png.toByteArray());
        } catch(IOException | WriterException ex) {throw new IllegalStateException("Unable to render QR code.",ex);}
    }
}
