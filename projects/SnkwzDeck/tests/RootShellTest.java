package io.orbit.launcher;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.*;
import java.util.*;
import java.util.concurrent.*;

/** Actual subprocess regression tests: simulated Android su rejects all command-line arguments. */
public class RootShellTest {
    static void check(boolean condition,String reason){if(!condition)throw new AssertionError(reason);}
    static Path dir,su,id;static String shellQuote(String s){return "'"+s.replace("'","'\"'\"'")+"'";}
    static void executable(Path p,String text)throws Exception{Files.writeString(p,text);check(p.toFile().setExecutable(true),"chmod test fixture");}
    static RootShell.Starter starter(){return ()->{ProcessBuilder pb=new ProcessBuilder(su.toString());pb.environment().put("PATH",dir+":"+System.getenv("PATH"));return pb.start();};}
    static RootShell.Result run(String c,boolean helper,long timeout)throws Exception{return RootShell.run(starter(),c,helper,timeout,p->{});}
    public static void main(String[] args)throws Exception{
        dir=Files.createTempDirectory("snkwz-su-test-");su=dir.resolve("su");id=dir.resolve("id");
        executable(su,"#!/bin/sh\nif [ \"$#\" != \"0\" ]; then echo \"su: invalid uid/gid '$1'\" >&2; exit 1; fi\nexec /bin/sh\n");executable(id,"#!/bin/sh\necho 0\n");
        Process previous=new ProcessBuilder(su.toString(),"-c","id").start();previous.waitFor();String previousError=new String(previous.getErrorStream().readAllBytes(),StandardCharsets.UTF_8);check(previous.exitValue()!=0&&previousError.contains("invalid uid/gid '-c'"),"reproduce original device error");System.out.println("REPRODUCED legacy call: "+previousError.trim());
        RootShell.Result r=run("printf 'command_ok\\n'; printf 'separate_warning\\n' >&2",false,2000);check(r.rooted()&&r.exitCode==0&&r.stdout.contains("command_ok")&&!r.stdout.contains("separate_warning")&&r.stderr.contains("separate_warning"),"stdout/stderr/uid separated");System.out.println("PASS uid-only su: zero arguments, interactive command, exit=0, separated stdout/stderr");
        try{run("printf 'helper_failed\\n' >&2; exit 9",false,2000);throw new AssertionError("must retain exit code");}catch(RootShell.RootUnavailable e){throw new AssertionError("helper failure must not imply no root",e);}catch(IOException e){check(e.getMessage().contains("exit=9")&&e.getMessage().contains("helper_failed"),"exit/stderr evidence");}System.out.println("PASS rooted helper failure: exit=9 and stderr retained, distinct from no Root");
        // Drain both streams concurrently even when stderr is larger than a pipe's capacity.
        r=run("awk 'BEGIN {for(i=0;i<12000;i++) print \"stderr_payload\" > \"/dev/stderr\"; print \"out_done\"}'",false,3000);check(r.stdout.contains("out_done")&&r.stderr.length()>64000,"concurrent drain prevents deadlock");System.out.println("PASS simultaneous stdout and >64 KiB stderr: no pipe deadlock");
        Path helper=dir.resolve("helper");executable(helper,"#!/bin/sh\nprintf 'READY\\n'\nwhile IFS= read -r line; do if [ \"$line\" = \"PING\" ]; then printf 'PONG\\n'; elif [ \"$line\" = \"STOP\" ]; then printf 'STOP released\\n'; exit 0; else printf 'bad_protocol:%s\\n' \"$line\" >&2; exit 8; fi; done\nexit 0\n");
        Process live=RootShell.start(starter(),shellQuote(helper.toString()),true,p->{});try(BufferedReader out=new BufferedReader(new InputStreamReader(live.getInputStream(),StandardCharsets.UTF_8))){check(out.readLine().equals(RootShell.ROOT_OK)&&out.readLine().equals("READY"),"persistent exec root handshake");live.getOutputStream().write("PING\nSTOP\n".getBytes(StandardCharsets.UTF_8));live.getOutputStream().flush();check(out.readLine().equals("PONG")&&out.readLine().equals("STOP released"),"helper stdin not polluted by exit");check(live.waitFor(2000,TimeUnit.MILLISECONDS)&&live.exitValue()==0,"persistent helper exit");}System.out.println("PASS live helper: stdin remains open for PING/STOP, no injected shell exit line");
        try{run(shellQuote(dir.resolve("helper missing").toString()),true,2000);throw new AssertionError("missing helper must fail");}catch(RootShell.RootUnavailable e){throw new AssertionError("uid was confirmed before failed exec",e);}catch(IOException e){check(e.getMessage().contains("exit=")&&e.getMessage().contains("helper missing"),"missing helper cause: "+e.getMessage());}System.out.println("PASS missing helper: root remains distinguishable from execution error");
        long started=System.nanoTime();try{run("sleep 3",false,150);throw new AssertionError("timeout expected");}catch(IOException e){check(e.getMessage().contains("超时"),"timeout reason");}check((System.nanoTime()-started)/1000000<1500,"cleanup must not block timeout on inherited stdout pipes");System.out.println("PASS timeout: bounded return and asynchronous process/stream cleanup");
        executable(id,"#!/bin/sh\necho 2000\n");Path sentinel=dir.resolve("must-not-run");try{run("touch "+shellQuote(sentinel.toString()),false,2000);throw new AssertionError("no-root refusal expected");}catch(RootShell.RootUnavailable e){check(e.getMessage().contains("exit=77")&&e.getMessage().contains("uid=2000"),"non-root diagnostics");}check(!Files.exists(sentinel),"never execute privileged work without uid=0");System.out.println("PASS no Root: uid=2000, exit=77, guarded command never runs; ordinary-mode signal");
        executable(su,"#!/bin/sh\necho 'Permission denied by root manager' >&2\nexit 1\n");try{run("id",false,2000);throw new AssertionError("denied root must fail");}catch(RootShell.RootUnavailable e){check(e.getMessage().contains("Permission denied"),"root manager denial retained");}System.out.println("PASS denied authorization: stderr and exit status produce ordinary-mode signal");
        System.out.println("RootShell regression cases passed.");
    }
}
