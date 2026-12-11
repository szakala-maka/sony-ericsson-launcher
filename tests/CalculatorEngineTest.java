package dev.k770.launcher;

public final class CalculatorEngineTest {
    private static int checks;
    private static void value(String input,double expected){checks++;double actual=new CalculatorEngine(input,7).parse();if(Math.abs(actual-expected)>1e-8)throw new AssertionError(input+" => "+actual+"; expected "+expected);}
    private static void invalid(String input){checks++;try{new CalculatorEngine(input,7).parse();}catch(IllegalArgumentException ex){return;}throw new AssertionError("Accepted invalid expression: "+input);}
    public static void main(String[] args){
        value("2+3*4",14);value("(2+3)*4",20);value("2^3^2",512);value("-2^2",-4);value("(-2)^2",4);value("2^-3",.125);
        value("sqrt(81)+2^3",17);value("sin(30)",.5);value("cos(60)",.5);value("tan(45)",1);value("abs(-3)",3);
        value("log(100)",2);value("ln(e)",1);value("ans+1",8);value("1e3/4",250);value("10%3",1);value("2*pi",2*Math.PI);
        value("2×3+8÷4−1",7);value(" 1 + .5 ",1.5);value("1e-3",.001);value("2--3",5);value("0^0",1);
        for(String bad:new String[]{"1/0","sqrt(-1)","2**3","sin 2","tan(90)","2pi","","1e309","log(0)","ln(-1)","10%0","foo(2)","1.2.3","1e","(2+3","2+3)","2abc","Math.random()","1;exit()","ans()"})invalid(bad);
        String deep="1";for(int i=0;i<80;i++)deep="("+deep+")";invalid(deep);
        StringBuilder longText=new StringBuilder();for(int i=0;i<2050;i++)longText.append('1');invalid(longText.toString());
        System.out.println("PASS "+checks+" calculator checks");
    }
}
