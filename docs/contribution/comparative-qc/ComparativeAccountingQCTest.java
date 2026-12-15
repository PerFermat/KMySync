package de.spahr.ausgaben.export;

import android.content.Context;
import androidx.test.core.app.ApplicationProvider;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import de.spahr.ausgaben.db.Booking;
import de.spahr.ausgaben.db.BookingSplit;
import de.spahr.ausgaben.db.AnalysisExtra;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.*;
import static org.junit.Assert.*;

/** Private comparison harness: exercises actual KmyImporter and KmyExporter without production changes.
 * Results are observations, not assertions that every revision should pass. Expected values are
 * independently derived from fixture source splits. No personal financial data. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class ComparativeAccountingQCTest {
    private final Context ctx=ApplicationProvider.getApplicationContext();
    // id:type:transaction minor units[:currency:account minor units]. Amounts are signed.
    private static final String[][] CASES={
      {"T01","Bank:1:-10000 Rent:13:10000"},
      {"T02","Bank:1:10000 Salary:12:-10000"},
      {"T03","Bank:1:-10000 Cash:3:10000"},
      {"T04","Bank:1:-10000 Rent:13:6000 Power:13:4000"},
      {"T05","Bank:1:-1000000 Loan:4:800000 Interest:13:200000"},
      {"T06","Bank:1:-38500 Cash:3:-500 Rent:13:35000 Power:13:4000"},
      {"T07","Cash:3:-5000 Bank:1:-45000 Rent:13:50000"},
      {"T08","Cash:3:-45000 Asset:9:50000 Power:13:-5000"},
      {"T09","Bank:1:-8000 Cash:3:3000 Salary:12:5000"},
      {"T10","Bank:1:-10000 Cash:3:10000 Fee:13:2000 Interest:12:-2000"},
      {"T11","FD:9:-10000000 Bank:1:10720000 Interest:12:-800000 TDS:13:80000"},
      {"T12","OldFD:9:-10000000 NewFD:9:10720000 Interest:12:-800000 TDS:13:80000"},
      {"T13","Bank:1:-600000 Bank:1:-400000 Loan:4:800000 Interest:13:200000"},
      {"T14","Bank:1:-6000 Bank:1:-4000 Rent:13:10000"},
      {"T15","Bank:1:-10000 Cash:3:3000 Savings:1:7000"},
      {"T16","Bank:1:-10000 Cash:3:3000 Savings:1:5000 Fee:13:2000"},
      {"T17","Bank:1:-10000 Cash:3:0 Rent:13:10000"},
      {"T18","Bank:1:-10000 Cash:3:10000 Fee:13:0"},
      {"T19","ZBank:1:-5000 ABank:1:-5000 Rent:13:10000"},
      {"T20","Foreign:1:-10000:USD:-125 Bank:1:8000 Fee:13:2000","80"},
      {"T21","ForeignA:1:-10000:USD:-125 ForeignB:1:8000:USD:100 Fee:13:2000","80"},
      {"T22","Foreign:1:-8100:USD:-100 Bank:1:8099 Fee:13:1","81"},
      {"T23","Cash:3:-5000 Bank:1:-45000 Rent:13:50000","","Cash"},
      {"T24","Cash:3:-5000 Bank:1:-45000 Rent:13:50000","","Bank"},
      {"T25","Bank:1:-5000 Bank:1:5000 Cash:3:-2000 Fee:13:2000"},
      {"T26","FD:9:-10000000 Bank:1:10720000 TDSReceivable:9:80000 Interest:12:-800000"},
      {"T27","Cash:3:5000 Bank:1:45000 Interest:12:-50000"},
      {"T28","Rent:13:50000 Cash:3:-5000 Bank:1:-45000"},
      {"T29","Cash:3:0 Bank:1:-10000 Loan:4:8000 Interest:13:2000"},
      {"T30","Bank:1:-10000 Cash:3:-500 Rent:13:6000 Rent:13:4500"}
    };
    static class S {
       String name,cur; int type; long val,shares;
       S(String row){String[] a=row.split(":"); name=a[0]; type=Integer.parseInt(a[1]); val=Long.parseLong(a[2]); cur=a.length>3?a[3]:"INR"; shares=a.length>4?Long.parseLong(a[4]):val;}
       boolean cat(){return type==12||type==13;}
    }
    static class Fixture {
       final List<S> rows=new ArrayList<>();
       final Map<String,S> accounts=new TreeMap<>();
       final Map<String,String> ids=new TreeMap<>();
       final List<String> scope=new ArrayList<>();
       final Map<String,Long> expectedBalances=new TreeMap<>(), expectedCats=new TreeMap<>();
       final long fx;
       Fixture(String[] c) {
          for(String item:c[1].split(" ")){S s=new S(item); rows.add(s); accounts.put(s.name,s);}
          int n=0;
          for(S s:accounts.values()){
            ids.put(s.name,String.format(Locale.ROOT,"A%06d",++n));
            if(!s.cat()&&(c.length<4||c[3].equals(s.name))) scope.add(s.name);
          }
          fx=c.length>2&&!c[2].isEmpty()?Long.parseLong(c[2]):1;
          long net=0;
          for(S s:rows){net+=s.val;if(s.cat())expectedCats.merge(s.name,s.val,Long::sum);else if(scope.contains(s.name))expectedBalances.merge(s.name,s.shares,Long::sum);}
          assertEquals("fixture must balance",0,net);
          expectedCats.values().removeIf(v->v==0);
       }
       String xml(){
          StringBuilder x=new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?><!DOCTYPE KMYMONEY-FILE><KMYMONEY-FILE><FILEINFO><CREATION_DATE date=\"2026-01-01\"/><LAST_MODIFIED_DATE date=\"2026-01-01\"/><VERSION id=\"1\"/><FIXVERSION id=\"11\"/></FILEINFO><PAYEES/><ACCOUNTS count=\""+accounts.size()+"\">");
          for(S s:accounts.values()){
             String parent=s.type==12?"Income":s.type==13?"Expense":s.type==4?"Liability":"Asset";
             x.append("<ACCOUNT id=\""+ids.get(s.name)+"\" parentaccount=\"AStd::"+parent+"\" lastreconciled=\"\" lastmodified=\"2026-01-01\" institution=\"\" opened=\"2026-01-01\" number=\"\" type=\""+s.type+"\" name=\""+s.name+"\" description=\"\" currency=\""+s.cur+"\"/>");
          }
          x.append("</ACCOUNTS><TRANSACTIONS count=\"1\"><TRANSACTION id=\"T000000000000000001\" postdate=\"2026-01-05\" entrydate=\"2026-01-05\" commodity=\"INR\" memo=\"\"><SPLITS>");
          int n=0;
          for(S s:rows)x.append("<SPLIT id=\"S"+String.format(Locale.ROOT,"%04d",++n)+"\" payee=\"\" reconciledate=\"\" action=\"\" reconcileflag=\"0\" value=\""+s.val+"/100\" shares=\""+s.shares+"/100\" price=\"1/1\" memo=\"\" account=\""+ids.get(s.name)+"\" number=\"\" bankid=\"\"/>");
          x.append("</SPLITS></TRANSACTION></TRANSACTIONS><SCHEDULES/><SECURITIES/><CURRENCIES count=\"2\"><CURRENCY id=\"INR\" name=\"Indian Rupee\" symbol=\"INR\" type=\"3\" saf=\"100\" pp=\"4\" scf=\"100\" rounding-method=\"0\"/><CURRENCY id=\"USD\" name=\"US Dollar\" symbol=\"USD\" type=\"3\" saf=\"100\" pp=\"4\" scf=\"100\" rounding-method=\"0\"/></CURRENCIES><PRICES/><BUDGETS/><KEYVALUEPAIRS><PAIR key=\"kmm-baseCurrency\" value=\"INR\"/></KEYVALUEPAIRS></KMYMONEY-FILE>");
          return x.toString();
       }
       long factor(String account){return accounts.get(account).cur.equals("USD")?fx:1;}
    }
    private KmyDocument doc(String xml)throws Exception{return new KmyDocument(xml.getBytes(StandardCharsets.UTF_8),ctx);}
    private static String marker(Booking b){try{return String.valueOf(b.getClass().getField("mixedSplit").get(b));}catch(Exception e){return b.kmyTxId;}}
    private static void emit(Map<String,Long> out,String cat,long value){if(cat!=null&&!cat.isEmpty()&&value!=0)out.merge(cat,value,Long::sum);}
    @Test public void nativeImportComparativeCases()throws Exception{
       int errors=0,bMatches=0,cMatches=0;
       for(String[] c:CASES){
         try {
          Fixture f=new Fixture(c);
          Map<String,List<Booking>> data=new KmyImporter(doc(f.xml()),ctx).bookingsForAccounts(f.scope,null);
          Map<String,Long> balances=new TreeMap<>(),cats=new TreeMap<>();
          List<String> details=new ArrayList<>(),unclassified=new ArrayList<>();
          for(String account:f.scope){
             List<Booking> bs=data.get(account);
             long total=0;
             if(bs==null||bs.isEmpty()){details.add(account+":NO_BOOKING");continue;}
             for(Booking b:bs){
                long signed=b.isIncome?b.amountCents:-b.amountCents;
                total+=signed;
                long fx=f.factor(account);
                details.add(account+":ledger="+signed+":transfer="+b.isTransfer+":marker="+marker(b)+":category="+b.category);
                if(!b.isTransfer){
                  if(b.parts!=null&&!b.parts.isEmpty())for(BookingSplit p:b.parts){emit(cats,p.category,(b.isIncome?-p.amountCents:p.amountCents)*fx);details.add(account+":part="+p.category+":"+p.amountCents+":"+p.categoryIsIncome);}
                  else if(b.category==null||b.category.isEmpty()){if(signed!=0)unclassified.add(account);}
                  else {emit(cats,b.category,-signed*fx);details.add(account+":categoryType="+b.categoryIsIncome);}
                }
                if(b.analysisExtras!=null)for(AnalysisExtra e:b.analysisExtras){emit(cats,e.category,(e.isIncome?-e.amountCents:e.amountCents)*fx);details.add(account+":extra="+e.category+":"+e.amountCents+":"+e.isIncome);}
             }
             balances.put(account,total);
          }
          cats.values().removeIf(v->v==0);
          boolean bm=f.expectedBalances.equals(balances);
          boolean cm=f.expectedCats.equals(cats)&&unclassified.isEmpty();
          if(bm)bMatches++;if(c.length<4&&cm)cMatches++;
          System.out.println("QC|"+c[0]+"|expectedBalances="+f.expectedBalances+"|actualBalances="+balances+"|balanceMatch="+bm+"|expectedSourceCats="+f.expectedCats+"|projectedCats="+cats+"|categoryMatch="+(c.length<4?String.valueOf(cm):"PARTIAL_SCOPE")+"|unclassified="+unclassified+"|rows="+details);
         }catch(Exception e){errors++;System.out.println("QC|"+c[0]+"|ERROR="+e);e.printStackTrace(System.out);}
       }
       System.out.println("QC_SUMMARY|cases="+CASES.length+"|balanceMatches="+bMatches+"|fullScopeCategoryMatches="+cMatches+"/28|errors="+errors);
       assertEquals("Native importer execution errors; see QC records",0,errors);
    }
    private static String accountingSplits(String xml){
        Pattern split=Pattern.compile("<SPLIT\\s[^>]*>");
        Matcher m=split.matcher(xml);StringBuilder b=new StringBuilder();
        while(m.find()){String tag=m.group();for(String a:new String[]{"account","value","shares","action","reconcileflag","reconciledate","price","bankid","number"}){
          Matcher q=Pattern.compile("\\b"+a+"=\"([^\"]*)\"").matcher(tag);b.append(a).append("=").append(q.find()?q.group(1):"MISSING").append(";");
        }b.append("\n");}return b.toString();
    }
    @Test public void nativeExportNoteRoundTrip()throws Exception{
      for(String target:new String[]{"T05","T06","T08","T13","T16","T20"}){
        String[] c=Arrays.stream(CASES).filter(row->row[0].equals(target)).findFirst().get();
        Fixture f=new Fixture(c);
        for(String account:f.scope){
          try{
            KmyDocument d=doc(f.xml());
            List<Booking> list=new KmyImporter(d,ctx).bookingsForAccounts(Collections.singletonList(account),null).get(account);
            if(list==null||list.size()!=1){System.out.println("EXPORT_QC|"+target+"|"+account+"|SKIPPED_NO_UNIQUE_BOOKING");continue;}
            Booking b=list.get(0);
            b.id=7;b.origAccount=b.account;b.origSignedCents=b.isIncome?b.amountCents:-b.amountCents;b.origCreatedAt=b.createdAt;b.origPayee=b.payee;b.note="QC note only";b.edited=true;b.exported=false;
            KmyExporter.Result r=new KmyExporter(d,ctx).build(Collections.emptyList(),Collections.singletonList(b),new HashMap<>());
            boolean same=accountingSplits(d.xml()).equals(accountingSplits(r.xml));
            boolean written=r.writtenIds.contains(7L);
            boolean note=r.xml.contains("QC note only");
            // Re-import exported XML to exercise parser and confirm native ledger balances.
            Map<String,List<Booking>> after=new KmyImporter(doc(r.xml),ctx).bookingsForAccounts(f.scope,null);
            Map<String,Long> afterBalances=new TreeMap<>();
            for(String a:f.scope){List<Booking> rows=after.get(a);if(rows!=null&&!rows.isEmpty())afterBalances.put(a,rows.stream().mapToLong(z->z.isIncome?z.amountCents:-z.amountCents).sum());}
            System.out.println("EXPORT_QC|"+target+"|"+account+"|written="+written+"|note="+note+"|accountingSplitsPreserved="+same+"|roundTripBalances="+afterBalances+"|sourceBalanceMatch="+f.expectedBalances.equals(afterBalances)+"|notFound="+r.notFound+"|skipped="+r.skipped);
          }catch(Exception e){System.out.println("EXPORT_QC|"+target+"|"+account+"|ERROR="+e);e.printStackTrace(System.out);}
        }
      }
    }
}
