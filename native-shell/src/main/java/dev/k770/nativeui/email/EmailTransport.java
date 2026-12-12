package dev.k770.nativeui.email;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import javax.net.ssl.*;

/** Small bounded IMAPS/POP3S and SMTP TLS client. No background scheduling or retries. */
public final class EmailTransport {
    public static final class Cancellation {
        private boolean cancelled;private Socket socket;
        public synchronized void cancel(){cancelled=true;close(socket);socket=null;}
        synchronized void bind(Socket s)throws IOException {if(cancelled){close(s);throw new IOException("Cancelled.");}socket=s;}
        public synchronized void check()throws IOException {if(cancelled||Thread.currentThread().isInterrupted())throw new IOException("Cancelled.");}
    }
    interface Connector {Socket connect(String host,int port,boolean tls,Cancellation cancellation)throws IOException;Socket upgrade(Socket socket,String host,int port,Cancellation cancellation)throws IOException;}
    private static final class VerifiedTls implements Connector {
        @Override public Socket connect(String host,int port,boolean tls,Cancellation cancel)throws IOException {Socket socket=new Socket();try{cancel.bind(socket);socket.connect(new InetSocketAddress(host,port),10000);socket.setSoTimeout(10000);return tls?upgrade(socket,host,port,cancel):socket;}catch(IOException|RuntimeException e){close(socket);throw e;}}
        @Override public Socket upgrade(Socket socket,String host,int port,Cancellation cancel)throws IOException {
            SSLSocket ssl=null;try{ssl=(SSLSocket)((SSLSocketFactory)SSLSocketFactory.getDefault()).createSocket(socket,host,port,true);cancel.bind(ssl);ssl.setSoTimeout(10000);SSLParameters params=ssl.getSSLParameters();params.setEndpointIdentificationAlgorithm("HTTPS");List<String> protocols=new ArrayList<>();for(String p:ssl.getSupportedProtocols())if(p.equals("TLSv1.2")||p.equals("TLSv1.3"))protocols.add(p);params.setProtocols(protocols.toArray(new String[0]));ssl.setSSLParameters(params);ssl.startHandshake();cancel.check();return ssl;}catch(IOException|RuntimeException e){close(ssl);close(socket);throw e;}
        }
    }
    private final Connector connector;
    public EmailTransport(){connector=new VerifiedTls();}
    EmailTransport(Connector fixtures){connector=fixtures;}
    private static void close(Socket s){if(s!=null)try{s.close();}catch(IOException ignored){}}
    private static final class Wire implements Closeable {
        Socket socket;InputStream in;OutputStream out;final Cancellation cancel;final long deadline=System.nanoTime()+120000000000L;int bytes;
        Wire(Socket socket,Cancellation cancel)throws IOException {this.cancel=cancel;set(socket);}
        void set(Socket s)throws IOException {socket=s;in=new BufferedInputStream(s.getInputStream());out=s.getOutputStream();}
        void check()throws IOException {cancel.check();if(System.nanoTime()>deadline)throw new IOException("Mail operation timed out.");}
        int read()throws IOException {check();if(++bytes>10*1024*1024)throw new IOException("Server response limit exceeded.");int b=in.read();if(b<0)throw new EOFException("Mail connection ended.");return b;}
        String line()throws IOException {ByteArrayOutputStream b=new ByteArrayOutputStream();for(;;){int ch=read();if(ch=='\n'){byte[] raw=b.toByteArray();if(raw.length==0||raw[raw.length-1]!='\r')throw new IOException("Invalid server line ending.");return new String(raw,0,raw.length-1,StandardCharsets.ISO_8859_1);}if(b.size()>=16384)throw new IOException("Server line is too long.");if(ch==0)throw new IOException("Invalid server response.");b.write(ch);}}
        byte[] literal(int n)throws IOException {if(n<0||n>EmailData.MAX_WIRE)throw new IOException("Message exceeds the download limit.");byte[] raw=new byte[n];for(int i=0;i<n;i++)raw[i]=(byte)read();return raw;}
        void command(String command)throws IOException {check();if(command.indexOf('\r')>=0||command.indexOf('\n')>=0||command.length()>8192)throw new IOException("Invalid mail command.");for(int i=0;i<command.length();i++)if(command.charAt(i)>127||command.charAt(i)==0)throw new IOException("This server login requires ASCII account credentials.");out.write((command+"\r\n").getBytes(StandardCharsets.US_ASCII));out.flush();}
        @Override public void close(){EmailTransport.close(socket);}
    }
    private static String quote(String s)throws IOException {EmailData.credential(s);return "\""+s.replace("\\","\\\\").replace("\"","\\\"")+"\"";}
    private static List<String> imap(Wire w,String tag,String command,List<byte[]> literals)throws IOException {
        w.command(tag+" "+command);List<String> lines=new ArrayList<>();for(int i=0;i<2000;i++){String line=w.line();if(line.startsWith(tag+" ")){if(!line.regionMatches(true,tag.length()+1,"OK",0,2)||line.length()>tag.length()+3&&line.charAt(tag.length()+3)!=' ')throw new IOException("The IMAP server rejected the operation.");return lines;}if(line.startsWith("* BYE"))throw new IOException("The IMAP server closed the session.");lines.add(line);Matcher m=Pattern.compile("\\{([0-9]+)\\}$").matcher(line);if(m.find()){long n;try{n=Long.parseLong(m.group(1));}catch(NumberFormatException e){throw new IOException("Invalid IMAP literal.");}if(n>EmailData.MAX_WIRE||literals==null||literals.size()>=1)throw new IOException("IMAP literal limit exceeded.");literals.add(w.literal((int)n));}}
        throw new IOException("Too many IMAP response lines.");
    }
    public List<EmailData.Message> sync(EmailData.Account a,Cancellation cancel)throws IOException {a.validate(false);return a.pop3?pop3(a,cancel):imap(a,cancel);}
    private List<EmailData.Message> imap(EmailData.Account a,Cancellation cancel)throws IOException {
        List<EmailData.Message> result=new ArrayList<>();try(Wire w=new Wire(connector.connect(a.incoming,a.incomingPort,true,cancel),cancel)){
            String hello=w.line();if(!hello.startsWith("* OK ")&&!hello.equals("* OK"))throw new IOException("Unexpected IMAP greeting.");imap(w,"E1","LOGIN "+quote(a.username)+" "+quote(a.password),null);
            List<String> selected=imap(w,"E2","EXAMINE INBOX",null);String validity=null;for(String line:selected){Matcher m=Pattern.compile("\\[UIDVALIDITY ([1-9][0-9]{0,9})\\]",Pattern.CASE_INSENSITIVE).matcher(line);if(m.find())validity=m.group(1);}if(validity==null)throw new IOException("IMAP server omitted UIDVALIDITY.");
            List<String> search=imap(w,"E3","UID SEARCH ALL",null);List<Long> ids=new ArrayList<>();for(String line:search)if(line.equals("* SEARCH")||line.startsWith("* SEARCH ")){String tail=line.substring(8).trim();if(!tail.isEmpty())for(String id:tail.split(" +")){if(!id.matches("[1-9][0-9]{0,9}"))throw new IOException("Invalid IMAP UID.");long uid=Long.parseLong(id);if(uid>4294967295L||ids.size()>=4000)throw new IOException("IMAP mailbox search limit exceeded.");if(ids.contains(uid))throw new IOException("Duplicate IMAP UID.");ids.add(uid);}}
            Collections.sort(ids);for(int i=Math.max(0,ids.size()-30);i<ids.size();i++){cancel.check();long uid=ids.get(i);List<byte[]> bodies=new ArrayList<>();List<String> lines=imap(w,"F"+i,"UID FETCH "+uid+" (UID BODY.PEEK[])",bodies);boolean matched=false;for(String line:lines)if(Pattern.compile("^\\* [0-9]+ FETCH \\(.*\\bUID "+uid+"(?:[ )]).*\\{[0-9]+\\}$",Pattern.CASE_INSENSITIVE).matcher(line).matches())matched=true;
                if(bodies.size()!=1||!matched)throw new IOException("IMAP fetch identity mismatch.");EmailData.Message message=EmailMime.parse(bodies.get(0));message.remote="imap:"+validity+":"+uid;result.add(message);}
            // Closing the read-only session needs no additional server response.
        }return result;
    }
    private static void popOk(Wire w)throws IOException {String line=w.line();if(!line.equals("+OK")&&!line.startsWith("+OK "))throw new IOException("The POP3 server rejected the operation.");}
    private List<EmailData.Message> pop3(EmailData.Account a,Cancellation cancel)throws IOException {
        List<EmailData.Message> result=new ArrayList<>();try(Wire w=new Wire(connector.connect(a.incoming,a.incomingPort,true,cancel),cancel)){
            popOk(w);w.command("USER "+a.username);popOk(w);w.command("PASS "+a.password);popOk(w);w.command("UIDL");popOk(w);List<String[]> ids=new ArrayList<>();boolean done=false;
            for(int i=0;i<4001;i++){String line=w.line();if(line.equals(".")){done=true;break;}String[] pair=line.split(" ",-1);if(pair.length!=2||!pair[0].matches("[1-9][0-9]{0,8}")||!pair[1].matches("[!-~]{1,70}"))throw new IOException("Invalid POP3 message identity.");for(String[] prior:ids)if(prior[0].equals(pair[0])||prior[1].equals(pair[1]))throw new IOException("Duplicate POP3 message identity.");ids.add(pair);}if(!done)throw new IOException("POP3 mailbox limit exceeded.");
            for(int i=Math.max(0,ids.size()-30);i<ids.size();i++){w.command("RETR "+ids.get(i)[0]);popOk(w);ByteArrayOutputStream raw=new ByteArrayOutputStream();done=false;for(int lines=0;lines<30000;lines++){String line=w.line();if(line.equals(".")){done=true;break;}if(line.startsWith(".."))line=line.substring(1);byte[] bytes=(line+"\r\n").getBytes(StandardCharsets.ISO_8859_1);if(raw.size()+bytes.length>EmailData.MAX_WIRE)throw new IOException("Message exceeds the download limit.");raw.write(bytes);}if(!done)throw new IOException("POP3 response limit exceeded.");EmailData.Message m=EmailMime.parse(raw.toByteArray());m.remote="pop3:"+ids.get(i)[1];result.add(m);}
        }return result;
    }
    private static List<String> smtp(Wire w,int expected)throws IOException {List<String> lines=new ArrayList<>();String code=null;for(int i=0;i<100;i++){String line=w.line();if(line.length()<4||!line.substring(0,3).matches("[0-9]{3}")||line.charAt(3)!=' '&&line.charAt(3)!='-')throw new IOException("Invalid SMTP reply.");if(code==null)code=line.substring(0,3);else if(!line.startsWith(code))throw new IOException("Inconsistent SMTP reply.");lines.add(line.substring(4));if(line.charAt(3)==' '){if(Integer.parseInt(code)!=expected)throw new IOException("The SMTP server rejected the operation.");return lines;}}throw new IOException("SMTP reply limit exceeded.");}
    private static boolean capability(List<String> lines,String word){for(String line:lines)if(line.toUpperCase(Locale.ROOT).equals(word)||line.toUpperCase(Locale.ROOT).startsWith(word+" "))return true;return false;}
    /** Caller MUST durably mark SENDING before this call, and UNKNOWN on every failure. */
    public void send(EmailData.Account a,EmailData.Message message,Cancellation cancel)throws IOException {
        a.validate(true);byte[] mime=EmailMime.compose(a,message);List<String> recipients=EmailData.recipients(message.to);recipients.addAll(EmailData.recipients(message.cc));
        try(Wire w=new Wire(connector.connect(a.outgoing,a.smtpPort,!a.smtpStartTls,cancel),cancel)){
            smtp(w,220);w.command("EHLO sony.local");List<String> caps=smtp(w,250);if(a.smtpStartTls){if(!capability(caps,"STARTTLS"))throw new IOException("The SMTP server does not offer required STARTTLS.");w.command("STARTTLS");smtp(w,220);w.set(connector.upgrade(w.socket,a.outgoing,a.smtpPort,cancel));w.command("EHLO sony.local");caps=smtp(w,250);}
            if(!a.smtpUsername.isEmpty()){
                boolean plain=false;for(String cap:caps)if(cap.toUpperCase(Locale.ROOT).startsWith("AUTH ")&&Arrays.asList(cap.toUpperCase(Locale.ROOT).split(" +")).contains("PLAIN"))plain=true;if(!plain)throw new IOException("The SMTP server does not offer supported password authentication.");String token=Base64.getEncoder().encodeToString(("\0"+a.smtpUsername+"\0"+a.smtpPassword).getBytes(StandardCharsets.UTF_8));w.command("AUTH PLAIN "+token);smtp(w,235);
            }
            w.command("MAIL FROM:<"+EmailData.mailbox(a.address)+">");smtp(w,250);for(String to:recipients){w.command("RCPT TO:<"+to+">");smtp(w,250);}w.command("DATA");smtp(w,354);w.check();
            // Generated base64 text cannot contain a leading dot. Still dot-stuff every line.
            String text=new String(mime,StandardCharsets.US_ASCII);w.check();
            String stuffed=text.replaceAll("(?m)^\\.","..");w.out.write(stuffed.getBytes(StandardCharsets.US_ASCII));if(!stuffed.endsWith("\r\n"))w.out.write(new byte[]{13,10});w.out.write(new byte[]{46,13,10});w.out.flush();smtp(w,250);
            // A 250 after DATA means accepted by this server, not recipient delivery.
        }
    }
}
