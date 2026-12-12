package dev.k770.nativeui.email;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.KeyStore;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.net.ssl.*;

/** Local fixtures only. Assertions do not include passwords or mail bodies in failures. */
public final class EmailCoreTest {
    static int checks;
    static void check(boolean value,String name){checks++;if(!value)throw new AssertionError(name);}
    interface Action {void run()throws Exception;}
    static void rejects(Action a,String name)throws Exception {checks++;try{a.run();}catch(IOException expected){return;}throw new AssertionError("Expected rejection: "+name);}
    static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
    static EmailData.Account account(){EmailData.Account a=new EmailData.Account();a.name="Fixture";a.address="sender@example.invalid";a.incoming=a.outgoing="127.0.0.1";a.username="fixture";a.password="local-only";a.smtpUsername="fixture";a.smtpPassword="local-only";return a;}
    static EmailData.Message message(EmailData.Account a){EmailData.Message m=new EmailData.Message();m.account=a.id;m.from=a.address;m.to="recipient@example.invalid";m.subject="Subject € 😀";m.body="Hello\n.line\nTwo 😀";return m;}
    static byte[] mail(){return bytes("From: Sender <one@example.invalid>\r\nTo: two@example.invalid\r\nSubject: =?UTF-8?B?SGVsbG8g4oKs?=\r\nContent-Type: text/plain; charset=UTF-8\r\n\r\nFixture body €\r\n");}
    static void modelAndMime()throws Exception {
        for(String bad:new String[]{"a@b\r\nRCPT TO:x@y","a b@c","a@c/path","a@c..d",".a@b","a.@b","a@b>"})rejects(()->EmailData.mailbox(bad),"address injection");
        check(EmailData.mailbox("a+b@example.invalid").equals("a+b@example.invalid"),"plus address");
        for(String bad:new String[]{"https://example.invalid","a/b","a\r\nX","a..b","-bad.example",""})rejects(()->EmailData.host(bad),"host input");
        rejects(()->EmailData.port(0),"port zero");rejects(()->EmailData.port(65536),"port overflow");
        check(EmailData.recipients("a@b; c@d, e@f").size()==3,"recipient separators");
        StringBuilder many=new StringBuilder();for(int i=0;i<21;i++)many.append("a@b,");rejects(()->EmailData.recipients(many.toString()),"recipient bound");
        EmailData.Account a=account();EmailData.Message m=message(a);byte[] encoded=EmailMime.compose(a,m);EmailData.Message decoded=EmailMime.parse(encoded);
        check(decoded.subject.equals(m.subject),"unicode subject roundtrip");check(decoded.body.trim().equals(m.body),"unicode body and dot roundtrip");check(m.messageId.equals(decoded.messageId),"stable message identity");
        a.displayName="Friendly €";check(EmailMime.parse(EmailMime.compose(a,m)).from.contains("Friendly €"),"encoded sender");
        m.subject="subject\r\nBcc: other@invalid";rejects(()->EmailMime.compose(a,m),"header injection");m.subject="";m.to="";rejects(()->EmailMime.compose(a,m),"empty recipients");m.to="a@b";
        check(EmailMime.parse(mail()).subject.equals("Hello €"),"encoded word");
        check(EmailMime.header("=?UTF-8?Q?hello?= \t =?UTF-8?Q?_world?=").equals("hello world"),"adjacent encoded words");
        check(EmailMime.parse(bytes("Received: a\r\nReceived: b\r\nSubject: hi\r\nContent-Type: text/plain\r\n\r\nhi")).body.equals("hi"),"repeated trace headers");
        check(EmailMime.parse(bytes("Subject: hi\r\n folded\r\nContent-Type: text/plain\r\nContent-Transfer-Encoding: quoted-printable\r\n\r\na=3Db=0Ac=\r\nd")).body.equals("a=b\ncd"),"folding and quoted printable");
        String multi="Content-Type: multipart/mixed; boundary=outer\r\n\r\npreamble\r\n--outer\r\nContent-Type: multipart/alternative; boundary=inner\r\n\r\n--inner\r\nContent-Type: text/html; charset=UTF-8\r\n\r\n<script>bad()</script><p>Hello<img src='https://invalid/x'></p>\r\n--inner\r\nContent-Type: text/plain; charset=UTF-8\r\n\r\nPlain €\r\n--inner--\r\n--outer\r\nContent-Type: application/octet-stream\r\nContent-Disposition: attachment; filename=run.exe\r\nContent-Transfer-Encoding: base64\r\n\r\nYWJj\r\n--outer--\r\n";
        EmailData.Message multipart=EmailMime.parse(bytes(multi));check(multipart.body.equals("Plain €"),"prefer plain alternative");check(multipart.attachments==1,"attachment counted");
        String html="Content-Type: text/html; charset=UTF-8\r\n\r\n<head>hidden</head><style>css</style><script>bad()</script><p>Visible &amp; text<img src='https://invalid/x'></p>";
        String rendered=EmailMime.parse(bytes(html)).body;check(rendered.contains("Visible & text")&&!rendered.contains("bad")&&!rendered.contains("https://"),"HTML is inert text");
        for(String bad:new String[]{"Subject: a\r\nSubject: b\r\n\r\nx","Bad header\r\n\r\nx","Content-Type: text/plain; charset=unknown-codepage\r\n\r\nx","Content-Type: text/plain\r\nContent-Transfer-Encoding: base64\r\n\r\n!@##","Content-Type: text/plain\r\nContent-Transfer-Encoding: quoted-printable\r\n\r\na=ZZ","Content-Type: multipart/mixed; boundary=x\r\n\r\n--x\r\n\r\nx","Content-Type: multipart/mixed; boundary=x; boundary=y\r\n\r\nx"})rejects(()->EmailMime.parse(bytes(bad)),"hostile MIME");
        rejects(()->EmailMime.parse(new byte[EmailData.MAX_WIRE+1]),"wire bound");
        byte[] malformed=bytes("Content-Type: text/plain; charset=UTF-8\r\n\r\n ");malformed[malformed.length-1]=(byte)0xff;rejects(()->EmailMime.parse(malformed),"malformed UTF8");
        String nested="Content-Type: text/plain\r\n\r\nend";for(int i=0;i<10;i++)nested="Content-Type: multipart/mixed; boundary=b"+i+"\r\n\r\n--b"+i+"\r\n"+nested+"\r\n--b"+i+"--\r\n";final byte[] deep=bytes(nested);rejects(()->EmailMime.parse(deep),"nesting bound");
        EmailData d=new EmailData();d.accounts.add(a);d.selected=a.id;EmailData.Message stored=message(a);d.add(stored);byte[] store=EmailCodec.encode(d);EmailData loaded=EmailCodec.decode(store);check(loaded.messages.get(0).body.equals(stored.body),"store unicode");check(loaded.active().password.equals(a.password),"store secret roundtrip before encryption");
        rejects(()->EmailCodec.decode(Arrays.copyOf(store,store.length-1)),"truncated store");rejects(()->EmailCodec.decode(Arrays.copyOf(store,store.length+1)),"trailing store");final byte[] bad=store.clone();bad[0]=0;rejects(()->EmailCodec.decode(bad),"unknown store version");byte[] negative=store.clone();Arrays.fill(negative,4,8,(byte)0xff);rejects(()->EmailCodec.decode(negative),"negative allocation");
        d.messages.get(0).delivery=EmailData.Delivery.SENDING;d.recover();check(d.messages.get(0).delivery==EmailData.Delivery.UNKNOWN,"restart blocks resend");
        EmailData.Message r=EmailMime.parse(mail());r.remote="imap:1:4";d.merge(a,Arrays.asList(r));int before=d.messages.size();d.merge(a,Arrays.asList(r.copy()));check(d.messages.size()==before,"stable UID de-duplication");r=r.copy();r.remote="imap:2:4";d.merge(a,Arrays.asList(r));check(d.messages.size()==before+1,"UIDVALIDITY resets identity");
        EmailData duplicate=new EmailData();duplicate.accounts.add(a);duplicate.accounts.add(a.copy());byte[] duplicateBytes=EmailCodec.encode(duplicate);rejects(()->EmailCodec.decode(duplicateBytes),"duplicate account IDs");
    }
    interface Script {void run(Socket socket)throws Exception;}
    static final class Fixture implements AutoCloseable {
        final ServerSocket server;final Thread thread;volatile Throwable failure;final AtomicInteger connections=new AtomicInteger();
        Fixture(Script script)throws IOException {this(new ServerSocket(0,1,InetAddress.getLoopbackAddress()),script);}
        Fixture(ServerSocket server,Script script){this.server=server;thread=new Thread(()->{try(Socket socket=server.accept()){connections.incrementAndGet();socket.setSoTimeout(5000);script.run(socket);}catch(Throwable e){failure=e;}},"local-mail-fixture");thread.setDaemon(true);thread.start();}
        int port(){return server.getLocalPort();}
        @Override public void close()throws Exception {thread.join(6000);server.close();if(thread.isAlive())throw new AssertionError("Fixture did not finish");if(failure!=null)throw new AssertionError("Fixture failed",failure);}
    }
    static final class Lines {
        final InputStream in;final OutputStream out;
        Lines(Socket socket)throws IOException {in=socket.getInputStream();out=socket.getOutputStream();}
        String read()throws IOException {ByteArrayOutputStream bytes=new ByteArrayOutputStream();int b;while((b=in.read())!=-1){if(b=='\n')return new String(bytes.toByteArray(),StandardCharsets.US_ASCII).replace("\r","");if(bytes.size()>65536)throw new IOException("Fixture line bound");bytes.write(b);}throw new EOFException();}
        void send(String text)throws IOException {out.write(bytes(text));out.flush();}
        void expect(String start)throws IOException {check(read().startsWith(start),"client command "+start.split(" ")[0]);}
    }
    static EmailTransport local(){return new EmailTransport(new EmailTransport.Connector(){public Socket connect(String host,int port,boolean tls,EmailTransport.Cancellation c)throws IOException {if(!host.equals("127.0.0.1"))throw new IOException("Fixture host must be loopback");Socket s=new Socket();c.bind(s);s.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(),port),2000);s.setSoTimeout(3000);return s;}public Socket upgrade(Socket socket,String host,int port,EmailTransport.Cancellation c){return socket;}});}
    static void imapLogin(Lines w)throws Exception {w.send("* OK fixture\r\n");w.expect("E1 LOGIN ");w.send("E1 OK login\r\n");w.expect("E2 EXAMINE INBOX");w.send("* OK [UIDVALIDITY 77] value\r\nE2 OK selected\r\n");w.expect("E3 UID SEARCH ALL");w.send("* SEARCH 4\r\nE3 OK searched\r\n");w.expect("F0 UID FETCH 4 (UID BODY.PEEK[])");}
    static void imapScript(Socket s)throws Exception {Lines w=new Lines(s);imapLogin(w);byte[] raw=mail();w.send("* 1 FETCH (UID 4 BODY[] {"+raw.length+"}\r\n");w.out.write(raw);w.send(")\r\nF0 OK fetched\r\n");}
    static void protocol()throws Exception {
        try(Fixture f=new Fixture(EmailCoreTest::imapScript)){EmailData.Account a=account();a.incomingPort=f.port();List<EmailData.Message> result=local().sync(a,new EmailTransport.Cancellation());check(result.size()==1&&result.get(0).remote.equals("imap:77:4"),"IMAP fetch and UID scope");}
        try(Fixture f=new Fixture(s->{Lines w=new Lines(s);imapLogin(w);w.send("* 1 FETCH (UID 4 BODY[] {999999999}\r\n");})){EmailData.Account a=account();a.incomingPort=f.port();rejects(()->local().sync(a,new EmailTransport.Cancellation()),"oversized IMAP literal");}
        try(Fixture f=new Fixture(s->{Lines w=new Lines(s);imapLogin(w);byte[] raw=mail();w.send("* 1 FETCH (UID 9 BODY[] {"+raw.length+"}\r\n");w.out.write(raw);w.send(")\r\nF0 OK fetched\r\n");})){EmailData.Account a=account();a.incomingPort=f.port();rejects(()->local().sync(a,new EmailTransport.Cancellation()),"wrong UID body");}
        try(Fixture f=new Fixture(s->{Lines w=new Lines(s);w.send("* OK fixture\r\n");w.expect("E1 LOGIN");w.send("E1 NO denied\r\n");})){EmailData.Account a=account();a.incomingPort=f.port();rejects(()->local().sync(a,new EmailTransport.Cancellation()),"IMAP login rejected");}
        try(Fixture f=new Fixture(s->{Lines w=new Lines(s);w.send("+OK fixture\r\n");w.expect("USER ");w.send("+OK user\r\n");w.expect("PASS ");w.send("+OK auth\r\n");w.expect("UIDL");w.send("+OK ids\r\n1 stable-uid\r\n.\r\n");w.expect("RETR 1");w.send("+OK message\r\nFrom: a@b\r\nSubject: test\r\nContent-Type: text/plain\r\n\r\n..dot\r\n.\r\n");})){EmailData.Account a=account();a.pop3=true;a.incomingPort=f.port();List<EmailData.Message> result=local().sync(a,new EmailTransport.Cancellation());check(result.get(0).body.equals(".dot\n"),"POP3 dot transparency");check(result.get(0).remote.equals("pop3:stable-uid"),"POP3 stable UID");}
        EmailTransport.Cancellation stopped=new EmailTransport.Cancellation();stopped.cancel();rejects(()->local().sync(account(),stopped),"cancel before connection");
        CountDownLatch waiting=new CountDownLatch(1);try(Fixture f=new Fixture(s->{waiting.countDown();while(s.getInputStream().read()!=-1){};})){EmailData.Account a=account();a.incomingPort=f.port();EmailTransport.Cancellation c=new EmailTransport.Cancellation();ExecutorService executor=Executors.newSingleThreadExecutor();try{Future<?> call=executor.submit(()->{try{local().sync(a,c);throw new AssertionError("Cancellation returned success");}catch(IOException expected){}});check(waiting.await(2,TimeUnit.SECONDS),"blocking read fixture connected");long start=System.nanoTime();c.cancel();call.get(2,TimeUnit.SECONDS);check(System.nanoTime()-start<2000000000L,"cancellation closes blocking read");}finally{executor.shutdownNow();}}
    }
    static void smtpScript(Socket s,boolean drop,boolean startTls)throws Exception {Lines w=new Lines(s);w.send("220 fixture\r\n");w.expect("EHLO ");w.send("250-fixture\r\n250-AUTH PLAIN\r\n250 STARTTLS\r\n");if(startTls){w.expect("STARTTLS");w.send("220 upgrade\r\n");w.expect("EHLO ");w.send("250-fixture\r\n250 AUTH PLAIN\r\n");}smtpEnvelope(w,drop);}
    static void smtpEnvelope(Lines w,boolean drop)throws Exception {w.expect("AUTH PLAIN ");w.send("235 authenticated\r\n");w.expect("MAIL FROM:<sender@example.invalid>");w.send("250 sender\r\n");w.expect("RCPT TO:<recipient@example.invalid>");w.send("250 recipient\r\n");w.expect("DATA");w.send("354 continue\r\n");ByteArrayOutputStream message=new ByteArrayOutputStream();for(;;){String line=w.read();if(line.equals("."))break;message.write(bytes(line+"\r\n"));}check(EmailMime.parse(message.toByteArray()).subject.equals("Subject € 😀"),"SMTP receives full MIME");if(!drop)w.send("250 accepted\r\n");}
    static final class Memory implements EmailEngine.Persistence {byte[] bytes;boolean failWrites;int writes;Memory(EmailData d)throws IOException {bytes=EmailCodec.encode(d);}@Override public EmailData load()throws IOException {return EmailCodec.decode(bytes);}@Override public void save(EmailData d)throws IOException {if(failWrites)throw new IOException("Fixture write failed");bytes=EmailCodec.encode(d);writes++;}}
    static void sending()throws Exception {
        for(boolean startTls:new boolean[]{false,true})try(Fixture f=new Fixture(s->smtpScript(s,false,startTls))){EmailData.Account a=account();a.smtpStartTls=startTls;a.smtpPort=f.port();EmailData d=new EmailData();d.accounts.add(a);d.selected=a.id;EmailData.Message m=message(a);m.folder=EmailData.Folder.OUTBOX;m.delivery=EmailData.Delivery.READY;d.add(m);Memory memory=new Memory(d);EmailEngine engine=new EmailEngine(memory,local());EmailData sent=engine.send(m.id,new EmailTransport.Cancellation());check(sent.message(m.id).folder==EmailData.Folder.SENT,"accepted SMTP moves to Sent");check(memory.writes==2,"persist intent before send and accepted after");rejects(()->engine.send(m.id,new EmailTransport.Cancellation()),"accepted message cannot retry");}
        try(Fixture f=new Fixture(s->smtpScript(s,true,false))){EmailData.Account a=account();a.smtpPort=f.port();EmailData d=new EmailData();d.accounts.add(a);d.selected=a.id;EmailData.Message m=message(a);m.folder=EmailData.Folder.OUTBOX;m.delivery=EmailData.Delivery.READY;d.add(m);Memory memory=new Memory(d);EmailEngine engine=new EmailEngine(memory,local());rejects(()->engine.send(m.id,new EmailTransport.Cancellation()),"lost final send reply");check(memory.load().message(m.id).delivery==EmailData.Delivery.UNKNOWN,"lost reply durably unknown");rejects(()->engine.send(m.id,new EmailTransport.Cancellation()),"unknown message cannot retry");check(f.connections.get()==1,"no duplicate network submission");engine.load();check(f.connections.get()==1,"restore never connects");}
        EmailData.Account a=account();EmailData d=new EmailData();d.accounts.add(a);EmailData.Message m=message(a);m.folder=EmailData.Folder.OUTBOX;m.delivery=EmailData.Delivery.READY;d.add(m);Memory memory=new Memory(d);memory.failWrites=true;AtomicInteger connects=new AtomicInteger();EmailTransport transport=new EmailTransport(new EmailTransport.Connector(){public Socket connect(String h,int p,boolean t,EmailTransport.Cancellation c)throws IOException {connects.incrementAndGet();throw new IOException("Should not connect");}public Socket upgrade(Socket s,String h,int p,EmailTransport.Cancellation c){return s;}});rejects(()->new EmailEngine(memory,transport).send(m.id,new EmailTransport.Cancellation()),"pre-send durable write failure");check(connects.get()==0,"no send if durable write fails");
        memory.failWrites=false;EmailData crash=memory.load();crash.message(m.id).delivery=EmailData.Delivery.SENDING;memory.save(crash);EmailData recovery=new EmailEngine(memory,transport).load();check(recovery.message(m.id).delivery==EmailData.Delivery.UNKNOWN,"crash recovery unknown");check(connects.get()==0,"crash recovery offline");
        try(Fixture f=new Fixture(s->{Lines w=new Lines(s);w.send("220 fixture\r\n");w.expect("EHLO ");w.send("250 no-upgrade\r\n");check(w.in.read()==-1,"no credentials before required upgrade");})){a=account();a.smtpPort=f.port();a.smtpStartTls=true;final EmailData.Account noTls=a;rejects(()->local().send(noTls,message(noTls),new EmailTransport.Cancellation()),"STARTTLS downgrade rejected");}
        try(Fixture f=new Fixture(s->{Lines w=new Lines(s);w.send("220 fixture\r\n");w.expect("EHLO ");w.send("250-first\r\n550 different\r\n");})){a=account();a.smtpPort=f.port();final EmailData.Account inconsistent=a;rejects(()->local().send(inconsistent,message(inconsistent),new EmailTransport.Cancellation()),"SMTP inconsistent multiline codes");}
    }
    static SSLContext tlsContext(Path file,boolean trust)throws Exception {KeyStore keys=KeyStore.getInstance("PKCS12");try(InputStream in=Files.newInputStream(file)){keys.load(in,"fixture-only".toCharArray());}KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());km.init(keys,"fixture-only".toCharArray());TrustManagerFactory tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());tm.init(trust?keys:null);SSLContext context=SSLContext.getInstance("TLS");context.init(km.getKeyManagers(),tm.getTrustManagers(),null);return context;}
    static void tls(Path file)throws Exception {
        SSLContext server=tlsContext(file,true);SSLSocketFactory before=(SSLSocketFactory)SSLSocketFactory.getDefault();
        // Default OS trust must reject a self-signed fixture; no trust-all manager is used.
        try(Fixture f=new Fixture(server.getServerSocketFactory().createServerSocket(0,1,InetAddress.getLoopbackAddress()),s->{try{((SSLSocket)s).startHandshake();}catch(IOException expected){}})){EmailData.Account a=account();a.incomingPort=f.port();rejects(()->new EmailTransport().sync(a,new EmailTransport.Cancellation()),"untrusted TLS certificate");}
        SSLContext previous=SSLContext.getDefault();try{SSLContext.setDefault(tlsContext(file,true));
            try(Fixture f=new Fixture(server.getServerSocketFactory().createServerSocket(0,1,InetAddress.getLoopbackAddress()),s->{try{((SSLSocket)s).startHandshake();}catch(IOException expected){}})){EmailData.Account a=account();a.incomingPort=f.port();rejects(()->new EmailTransport().sync(a,new EmailTransport.Cancellation()),"trusted certificate wrong hostname");}
            try(Fixture f=new Fixture(server.getServerSocketFactory().createServerSocket(0,1,InetAddress.getLoopbackAddress()),EmailCoreTest::imapScript)){EmailData.Account a=account();a.incoming="localhost";a.incomingPort=f.port();check(new EmailTransport().sync(a,new EmailTransport.Cancellation()).size()==1,"verified local IMAPS roundtrip");}
            try(Fixture f=new Fixture(server.getServerSocketFactory().createServerSocket(0,1,InetAddress.getLoopbackAddress()),s->smtpScript(s,false,false))){EmailData.Account a=account();a.outgoing="localhost";a.smtpPort=f.port();new EmailTransport().send(a,message(a),new EmailTransport.Cancellation());check(true,"verified local SMTPS roundtrip");}
            try(Fixture f=new Fixture(socket->{
                Lines clear=new Lines(socket);clear.send("220 fixture\r\n");clear.expect("EHLO ");
                clear.send("250-fixture\r\n250 STARTTLS\r\n");clear.expect("STARTTLS");clear.send("220 upgrade\r\n");
                try(SSLSocket secure=(SSLSocket)server.getSocketFactory().createSocket(socket,"localhost",socket.getPort(),true)){
                    secure.setUseClientMode(false);secure.startHandshake();
                    Lines encrypted=new Lines(secure);encrypted.expect("EHLO ");encrypted.send("250-fixture\r\n250 AUTH PLAIN\r\n");
                    smtpEnvelope(encrypted,false);
                }
            })){
                EmailData.Account a=account();a.outgoing="localhost";a.smtpPort=f.port();a.smtpStartTls=true;
                new EmailTransport().send(a,message(a),new EmailTransport.Cancellation());check(true,"verified local SMTP STARTTLS");
            }
        }finally{SSLContext.setDefault(previous);}
    }
    public static void main(String[] args)throws Exception {modelAndMime();protocol();sending();if(args.length==1)tls(Paths.get(args[0]));System.out.println("PASS "+checks+" email core/protocol assertions (loopback fixtures only)");}
}
