package com.mars.tools;

import com.qiniu.util.Md5;

public class ParamsCheck {

    public static void main(String[] args) {
        System.out.println(encrypt("gebo","TICKET-ca8df52-93dd-42"));
        //System.out.println(decrypt("gebo","TICKET-ca8df52-93dd-42","61e0926140b6863f2bc7b10634b0fefb7"));
    }
    public static String encrypt(String userid,String Ticket_id){
        return Md5.md5((userid+"----"+Ticket_id).getBytes());
    }

    public static boolean decrypt(String userid,String Ticket_id,String token){
        String correctToken = Md5.md5((userid+"----"+Ticket_id).getBytes());
        if(correctToken.equals(token)){
            return true;
        }else{
            return false;
        }
    }


}
