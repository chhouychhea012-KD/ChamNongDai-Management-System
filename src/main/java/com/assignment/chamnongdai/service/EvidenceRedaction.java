package com.assignment.chamnongdai.service;

import java.awt.Color;
import java.io.*;
import javax.imageio.ImageIO;

final class EvidenceRedaction {
    private EvidenceRedaction(){}
    static PrivateImageService.Upload apply(PrivateImageService.Upload image,String areas) throws IOException{
        if(areas==null || areas.isBlank())return image;
        String[] lines=Rules.text(areas,320).split("\\R");
        if(lines.length>8)throw new IllegalArgumentException("Use up to eight redaction areas.");
        var bitmap=ImageIO.read(new ByteArrayInputStream(image.bytes()));
        var graphics=bitmap.createGraphics();
        try{
            graphics.setColor(Color.BLACK);
            for(String line:lines){
                String[] parts=line.strip().split("\\s*,\\s*");
                if(parts.length!=4)throw new IllegalArgumentException("Use four whole percentages for each redaction area.");
                int[] n=new int[4];
                for(int i=0;i<4;i++){
                    if(!parts[i].matches("[0-9]{1,3}"))throw new IllegalArgumentException("Use four whole percentages for each redaction area.");
                    n[i]=Integer.parseInt(parts[i]);
                }
                if(n[2]==0 || n[3]==0 || n[0]+n[2]>100 || n[1]+n[3]>100)throw new IllegalArgumentException("Redaction areas must fit inside the image.");
                int left=n[0]*bitmap.getWidth()/100,top=n[1]*bitmap.getHeight()/100;
                int right=((n[0]+n[2])*bitmap.getWidth()+99)/100,bottom=((n[1]+n[3])*bitmap.getHeight()+99)/100;
                graphics.fillRect(left,top,right-left,bottom-top);
            }
        }finally{graphics.dispose();}
        var out=new ByteArrayOutputStream();
        ImageIO.write(bitmap,image.type().equals("image/jpeg")?"jpeg":"png",out);
        if(out.size()>3*1024*1024)throw new IllegalArgumentException("Choose a JPEG or PNG up to 3 MB");
        return new PrivateImageService.Upload(out.toByteArray(),image.type(),image.width(),image.height());
    }
}
