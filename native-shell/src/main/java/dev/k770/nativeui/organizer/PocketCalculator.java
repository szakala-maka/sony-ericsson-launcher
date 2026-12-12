package dev.k770.nativeui.organizer;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/** Single pending operator, nine significant digits. The scientific editor is independent. */
final class PocketCalculator {
    private static final String[] SYMBOLS={"\u00f7","\u00d7","-","+"};
    private static final MathContext PRECISION=new MathContext(9,RoundingMode.HALF_UP);
    String first="0",operand="",result="",memory="",error="";
    int selected=3,operator=-1;

    String second(){return operator<0?"":SYMBOLS[operator]+(operand.isEmpty()?"":" "+operand);}
    String value(){return !result.isEmpty()?result:operator<0?first:operand;}
    private void replace(String text){if(operator<0)first=text;else operand=text;}

    void clear(){
        if(!result.isEmpty()||!error.isEmpty()){reset();selected=3;return;}
        if(operator>=0&&operand.isEmpty()){operator=-1;return;}
        String v=value();
        if(!v.isEmpty())v=v.substring(0,v.length()-1);
        replace(v.isEmpty()||v.equals("-")?"0":v);
    }
    void reset(){first="0";operand=result=error="";operator=-1;}
    void digit(char key){
        if(!result.isEmpty())reset();
        String v=value();
        if(v.endsWith("%"))return;
        if(key=='.'){
            if(!v.contains("."))replace((v.isEmpty()?"0":v)+".");
        }else if(key>='0'&&key<='9'&&v.replace("-","").replace(".","").length()<9){
            if(v.equals("0")||v.equals("-0"))v=v.substring(0,v.length()-1);
            replace(v+key);
        }
    }
    void memory(int row){
        if(row==0){if(!value().isEmpty())memory=value().replace("%","");}
        else if(row==1&&!memory.isEmpty()){
            if(!result.isEmpty())reset();
            replace(memory);
        }else if(row==2)memory="";
        else if(row==3){
            String v=value();
            if(v.isEmpty()||v.equals("0"))return;
            if(!result.isEmpty())reset();
            replace(v.startsWith("-")?v.substring(1):"-"+v);
        }
    }
    void select(int index){
        selected=index;
        if(index==4){digit('.');return;}
        if(index==5){
            if(!result.isEmpty()){String n=result;reset();first=n;}
            String v=value();
            if(!v.isEmpty()){
                replace(v.endsWith("%")?v.substring(0,v.length()-1):v+"%");
                if(operand.endsWith("%"))selected=6;
            }
            return;
        }
        if(index==6&&!result.isEmpty())return;
        if(operator>=0&&!operand.isEmpty()&&result.isEmpty()){
            BigDecimal a=new BigDecimal(first.replace("%",""));
            BigDecimal b=new BigDecimal(operand.replace("%",""));
            if(operand.endsWith("%")){
                b=b.movePointLeft(2);
                if(operator>=2)b=b.multiply(a);
            }
            BigDecimal n;
            switch(operator){
                case 0:
                    if(b.signum()==0){error="Cannot divide by zero";return;}
                    n=a.divide(b,PRECISION);break;
                case 1:n=a.multiply(b);break;
                case 2:n=a.subtract(b);break;
                default:n=a.add(b);
            }
            n=n.round(PRECISION).stripTrailingZeros();
            if(n.abs().compareTo(BigDecimal.ONE.scaleByPowerOfTen(9))>=0){
                error="Too large value entered";return;
            }
            result=n.setScale(Math.min(9,n.scale()),RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        }
        if(index<4){
            if(!result.isEmpty()){first=result;operand=result="";}
            operator=index;
        }else if(first.endsWith("%")&&operator<0)reset();
    }
}
