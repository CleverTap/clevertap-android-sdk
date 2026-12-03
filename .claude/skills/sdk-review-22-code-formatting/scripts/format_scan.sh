#!/usr/bin/env bash
# Formatting scan of ADDED lines only. Usage: format_scan.sh <base> <head> [--limit N] [--summary]
# Run inside a clean clone of the repo. Read-only. Prints "check | file:line | text" (hits are leads, not findings).
# Needs git and python3. Exit 0 always (2 for bad refs). Default line limit = 120 (detekt MaxLineLength in this repo).
set -u
BASE="${1:?base ref}"; HEAD="${2:-HEAD}"; shift 2 2>/dev/null || true
LIMIT=120; SUMMARY=0
while [ $# -gt 0 ]; do case "$1" in --limit) LIMIT="$2"; shift 2;; --summary) SUMMARY=1; shift;; *) shift;; esac; done
git rev-parse --verify -q "$BASE" >/dev/null || { echo "unknown base ref: $BASE" >&2; exit 2; }
git rev-parse --verify -q "$HEAD" >/dev/null || { echo "unknown head ref: $HEAD" >&2; exit 2; }
export FS_BASE="$BASE" FS_HEAD="$HEAD" FS_LIMIT="$LIMIT" FS_SUMMARY="$SUMMARY"
git diff -U0 --no-color --no-renames "$BASE...$HEAD" -- '*.kt' '*.java' '*.xml' '*.gradle' '*.kts' '*.md' '*.properties' '*.yml' \
  ':!*/build/*' ':!docs' ':!static' ':!*/generated/*' | python3 -I -c '
import sys,os,re,subprocess,collections
BASE,HEAD,LIMIT=os.environ["FS_BASE"],os.environ["FS_HEAD"],int(os.environ["FS_LIMIT"])
def show(ref,path):
    r=subprocess.run(["git","show",ref+":"+path],capture_output=True)
    return r.stdout.decode("utf8","replace") if r.returncode==0 else None
added=collections.OrderedDict(); noeol=set(); cur=None; n=0; prev_plus=None
for l in sys.stdin.read().split("\n"):
    if l.startswith("+++ b/"): cur=l[6:]; added.setdefault(cur,[]); continue
    if l.startswith("+++ ") or l.startswith("--- "): continue
    if l.startswith("@@"):
        n=int(re.search(r"\+(\d+)",l).group(1)); continue
    if cur is None: continue
    if l.startswith("+"):
        added[cur].append((n,l[1:])); prev_plus=(cur,n); n+=1
    elif l.startswith("\\") and prev_plus and prev_plus[0]==cur:
        noeol.add(cur)   # marker follows the last line of old or new side; verified below on head file
hits=[]
def hit(c,f,ln,t): hits.append((c,f,ln,t.strip()[:140]))
for f,lines in added.items():
    if not lines: continue
    ext=f.rsplit(".",1)[-1]; is_test=bool(re.search(r"/(test|androidTest|test_shared)/|^sample/",f))
    head=show(HEAD,f); base=show(BASE,f)
    if head is None: continue
    hl=head.split("\n")
    if f in noeol and not head.endswith("\n"): hit("no-eof-newline",f,len(hl),"file does not end with a newline")
    if head.endswith("\n\n") : hit("extra-eof-blank",f,len(hl)-1,"blank line(s) at end of file")
    addset={ln for ln,_ in lines}
    kj=ext in("kt","java")
    for ln,t in lines:
        s=t.strip()
        if "\t" in t: hit("tab",f,ln,t.replace("\t","<TAB>"))
        if t.endswith("\r"): hit("crlf",f,ln,"CR at end of line")
        elif ext!="md" and re.search(r"[ \t]+$",t) and s: hit("trailing-ws",f,ln,t+"<EOL>")
        elif ext!="md" and re.search(r"[ \t]+$",t): hit("whitespace-only-line",f,ln,"<spaces only>")
        if kj:
            m=len(t.rstrip("\r"))
            if m>LIMIT and not re.match(r"\s*(import|package) ",t) and not re.search(r"https?://\S{25,}",t) and not re.match(r"\s*(\*|//)?\s*\S+\s*$",t):
                hit("line-length>%d"%LIMIT,f,ln,"(%d cols) %s"%(m,t))
            code=re.sub(r"\"(\\.|[^\"\\])*\"|\x27(\\.|[^\x27\\])*\x27","S",t.split("//")[0])
            code=re.sub(r"`[^`]*`","N",code)
            if not is_test and not re.match(r"\s*(\*|/\*|\|)",t) and chr(34)*3 not in t and re.search(r",[^\s]",code): hit("no-space-after-comma",f,ln,t)
            if not is_test and re.match(r"import (static )?[\w.]+\.\*;?\s*$",t): hit("wildcard-import",f,ln,t)
            if ext=="kt" and re.match(r"import .*;\s*$",t): hit("semicolon-import",f,ln,t)
            if re.search(r"\b(if|for|while|when|catch|switch)\(",t) and not re.match(r"\s*(//|\*|/\*)",t) and "\"" not in t.split("(")[0]:
                hit("no-space-after-keyword",f,ln,t)
            if re.match(r"\s*\{\s*$",t) and ext=="java" or (ext=="kt" and re.match(r"\s*\{\s*$",t) and ln>1 and not re.search(r"[=\->(,]\s*$",hl[ln-2])):
                hit("brace-on-own-line",f,ln,t)
            if ln>=2 and not s and not hl[ln-2].strip() and (ln-1) in addset|{ln-1}:
                hit("double-blank-line",f,ln,"two blank lines in a row")
            if ext=="java" and s=="else" or ext=="java" and re.match(r"\s*else\b",t) and ln>=2 and hl[ln-2].strip()=="}":
                hit("else-on-new-line",f,ln,t)
            if ext=="java" and re.match(r"\s*(if|for|while) \(.*\)\s+[^{\s/].*;\s*$",t): hit("no-braces-oneline",f,ln,t)
            # braceless header followed by body on the next line(s)
            def hdr_only(x):
                m=re.match(r"\s*(\} )?(else )?(if|for|while) \(",x)
                if not m: return False
                d=0
                for i in range(m.end()-1,len(x)):
                    d+= (x[i]=="(") - (x[i]==")")
                    if d==0: return x[i+1:].strip()==""
                return False
            if hdr_only(t) or (ext=="java" and re.match(r"\s*else\s*$",t)):
                if ln<len(hl):
                    ind=len(t)-len(t.lstrip(" ")); b=hl[ln]
                    if b.strip() and not b.strip().startswith(("{","//","/*","&&","||",".","?",":","+")):
                        bi=len(b)-len(b.lstrip(" "))
                        c2=hl[ln+1] if ln+1<len(hl) else ""
                        two=c2.strip() and not c2.strip().startswith(("}","else","case","default")) and (len(c2)-len(c2.lstrip(" ")))==bi
                        if ext=="java" or two or bi<=ind:
                            hit("misleading-indent" if (two or bi<=ind) else "no-braces",f,ln,t+"  ->  "+b.strip()[:60])
                        elif ext=="kt":
                            hit("no-braces-next-line",f,ln,t+"  ->  "+b.strip()[:60])
        if ext=="xml" and "/drawable" not in f and re.match(r"\s*(<[A-Za-z/]|(android|app|tools|xmlns|style)(:[\\w.-]+)?=)",t) and not t.lstrip().startswith("<!--"):
            ind=len(t)-len(t.lstrip(" "))
            if ind%4: hit("xml-indent-not-4",f,ln,t)
        if ext in("gradle","kts") and s and not re.match(r"\s*([.*+)\]|&?:/-]|//)",t):
            ind=len(t)-len(t.lstrip(" "))
            if ind%4: hit("gradle-indent-not-4",f,ln,t)
        if ext=="md" and s.startswith("|") and ln>=2:
            pl=hl[ln-2].strip()
            if pl.startswith("|") and pl.replace("\\|","").count("|")!=s.replace("\\|","").count("|"): hit("md-table-columns",f,ln,t)
    # import order: report only if base was sorted (or file is new) and head is not
    if kj:
        def imps(txt):
            return [m.group(1) for m in re.finditer(r"^import (?:static )?([^\s;]+)",txt,re.M)] if txt else []
        def ok(L,e):
            if e=="kt":
                key=lambda x:(1 if x.startswith(("java.","javax.","kotlin.")) else 0,x)
                return L==sorted(L,key=key)
            ns=[x for x in L]; return ns==sorted(ns)
        hi,bi=imps(head),imps(base)
        if any(re.match(r"import ",t) for _,t in lines) and len(hi)>1 and not ok(hi,ext) and (base is None or ok(bi,ext)):
            first=[ln for ln,t in lines if t.startswith("import ")][0]
            hit("import-order",f,first,"imports are not sorted (sorted on base)")
        if base is None and ext=="kt" and not head.endswith("\n"): pass
order=collections.OrderedDict()
for h in hits: order.setdefault(h,None)
if os.environ["FS_SUMMARY"]!="1":
    for c,f,ln,t in order: print("%s | %s:%d | %s"%(c,f,ln,t))
cnt=collections.Counter(c for c,_,_,_ in order)
print("--- counts by check (added lines only, base...head, limit %d) ---"%LIMIT)
for k,v in cnt.most_common(): print("%5d  %s"%(v,k))
print("--- files with added lines: %d | added lines: %d ---"%(len(added),sum(len(v) for v in added.values())))
'
