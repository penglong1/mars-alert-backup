package com.mars.dutyandholiday;

import java.io.*;
import java.util.ArrayList;
import java.util.List;

public class Search {


    //public static final String filePath = "/Users/poger/Downloads/qingjia.txt";
    public static final String filePath = "/home/qboxserver/mars-alert/_package/qingjia.txt";

    public static void add(String tip) {
        //delete repeat
        String tipArr[] = tip.split("----");
        String searchStr = "----" + tipArr[0] + "----" + tipArr[1] + "----";
        List<String> results = search(searchStr);
        for (String result : results) {
            String resultArr[] = result.split("----");
            delete(Integer.parseInt(resultArr[1]));
        }
        ;
        if (createFile()) {
            List<String> lines = readLines();
            int lastNo = 1;
            if (lines.size() != 0) {
                String last = lines.get(lines.size() - 1);
                String[] lastArr = last.split("----");
                lastNo = Integer.parseInt(lastArr[1]);
                lastNo = lastNo + 1;
            }
            lines.add("防止删错" + "----" + lastNo + "----" + tip);
            write(lines);
        }
    }

    public static void delete(int number) {
        if (createFile()) {
            List<String> lines = readLines();
            for (int i = 0; i < lines.size(); i++) {
                if (lines.get(i).contains("防止删错" + "----" + number + "----")) {
                    lines.remove(i);
                    break;
                }
            }
            write(lines);
        }
    }


    public static List<String> search(String tip) {
        List<String> pipei = new ArrayList<String>();
        if (createFile()) {
            List<String> lines = readLines();
            for (int i = 0; i < lines.size(); i++) {
                if (lines.get(i).contains(tip)) {
                    pipei.add(lines.get(i));
                }
            }
        }
        return pipei;
    }

    public static boolean createFile() {
        boolean exist = true;
        File file = new File(filePath);
        if (!file.exists()) {
            try {
                file.createNewFile();
                exist = false;
            } catch (Exception e) {
                e.printStackTrace();
            }

        }
        return exist;
    }

    public static List<String> readLines() {
        File file = new File(filePath);
        List<String> lines = new ArrayList<String>();
        if (!createFile()) {
            return lines;
        } else {
            try {
                FileInputStream fs = new FileInputStream(file);
                InputStreamReader isr = new InputStreamReader(fs);
                BufferedReader bfr = new BufferedReader(isr);
                String str1 = "";
                while ((str1 = bfr.readLine()) != null) {
                    lines.add(str1);
                }
            } catch (Exception e) {
                e.printStackTrace();
            }

        }

        return lines;
    }

    public static void write(List<String> lines) {
        createFile();
        try {
            FileOutputStream fo = new FileOutputStream(filePath);
            for (String line : lines) {
                fo.write((line + "\n").getBytes("UTF-8"));
            }
        } catch (FileNotFoundException e) {
            e.printStackTrace();
        } catch (UnsupportedEncodingException e) {
            e.printStackTrace();
        } catch (IOException e) {
            e.printStackTrace();
        }

    }
}
