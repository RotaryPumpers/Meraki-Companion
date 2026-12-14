package com.rotarypumpers.meraki;

import java.util.LinkedHashSet;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

final class MachineError {
    static String label(int code) {
        return String.format(Locale.US,"Machine error E1 · 0x%04X",code);
    }

    static String history(JSONObject shot) {
        LinkedHashSet<Integer> codes=new LinkedHashSet<>();
        JSONArray saved=shot.optJSONArray("machine_e1_codes");
        if(saved!=null){
            for(int i=0;i<saved.length();i++) add(codes,saved.optInt(i));
        } else {
            JSONArray samples=shot.optJSONArray("samples");
            for(int i=0;samples!=null && i<samples.length();i++){
                JSONObject sample=samples.optJSONObject(i);
                JSONArray registers=sample==null?null:sample.optJSONArray("registers");
                if(registers!=null)add(codes,registers.optInt(34));
            }
        }
        StringBuilder result=new StringBuilder();
        for(int code:codes){
            if(result.length()>0)result.append(" · ");
            result.append(label(code));
        }
        return result.toString();
    }
    private static void add(LinkedHashSet<Integer> codes,int code){
        if(code>0 && code<=65535)codes.add(code);
    }
}
