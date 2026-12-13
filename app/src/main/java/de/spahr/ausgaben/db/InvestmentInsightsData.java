package de.spahr.ausgaben.db;

import de.spahr.ausgaben.reporting.Xirr;
import de.spahr.ausgaben.reporting.AccountHierarchy;
import java.time.Instant;
import java.time.ZoneId;
import java.util.*;

/** Since-inception performance of the selected securities, excluding cash accounts. */
public final class InvestmentInsightsData {
    public enum Issue { PRICE, CURRENCY, TRANSFER, CASH_FLOW, UNSUPPORTED }
    public final String currency;
    public final long asOf;
    public final List<SecurityRow> securities;
    public final Metrics portfolio;
    public final InvestmentHoldings holdings;
    /** Explicit user selection, never substituted for full-portfolio return. */
    public final Metrics selectedPortfolio;
    public final int selectedIncluded;
    public final List<String> selectedExcluded;
    public final long selectedKnownValue,excludedKnownValue;
    /** Available only when the full portfolio has unresolved inputs. Never substitutes for it. */
    public final Metrics partialPortfolio;
    public final int partialIncluded;
    public final List<String> partialExcluded;

    public static final class Metrics {
        public final long value, invested, proceeds, dividends;
        public final Set<Issue> issues;
        public final Xirr.Result xirr;
        public final int assumedZeroMovements;
        Metrics(long value,long invested,long proceeds,long dividends,Set<Issue> issues,List<Xirr.Flow> flows,int assumedZeroMovements) {
            this.assumedZeroMovements=assumedZeroMovements;
            this.value=value;this.invested=invested;this.proceeds=proceeds;this.dividends=dividends;
            this.issues=Collections.unmodifiableSet(EnumSet.copyOf(issues.isEmpty()?EnumSet.noneOf(Issue.class):issues));
            this.xirr=Xirr.solve(issues.isEmpty()?flows:Collections.emptyList());
        }
        public boolean complete(){return issues.isEmpty();}
        public long gain(){return Math.subtractExact(Math.addExact(Math.addExact(value,proceeds),dividends),invested);}
    }

    public static final class Movement {
        public final long date;
        public final String action,originalAction,classificationKey,note;
        public final double quantity;
        public final Long externalCents;
        public final boolean canClassify,manual,assumedZero;
        public final String classification;
        Movement(SecurityTx tx,String action,Long cents,String key,boolean canClassify,String classification,boolean assumedZero){
            this.date=tx.date;this.action=action;this.originalAction=tx.action;this.externalCents=cents;
            this.classificationKey=key;this.canClassify=canClassify;this.classification=classification;
            this.manual="noncash".equals(classification);this.assumedZero=assumedZero;this.note=tx.note;this.quantity=tx.shares;
        }
    }

    public static final class SecurityRow {
        public final String depot,name,securityId,exclusion;
        public final boolean sold;
        public final long priceDate;
        public final Metrics metrics;
        public final List<Movement> movements;
        SecurityRow(String depot,String name,String securityId,boolean sold,long date,Metrics metrics,List<Movement> movements,String exclusion){
            this.exclusion=exclusion;
            this.depot=depot;this.name=name;this.securityId=securityId;this.sold=sold;this.priceDate=date;this.metrics=metrics;
            this.movements=Collections.unmodifiableList(new ArrayList<>(movements));
        }
    }

    static final class Input {
        final String base;
        final Map<String,Account> accounts=new LinkedHashMap<>();
        final AccountHierarchy hierarchy;
        final Map<Long,Integer> assetClasses;
        final boolean hierarchyExpected;
        final Map<String,String> corporateActions,exclusions;
        final Set<String> scope;
        final List<Security> securities;
        final List<SecurityTx> txs;
        final List<SecurityDao.PricePoint> prices;
        final List<SecurityTxValueOverride> overrides;
        final List<FxRate> rates;
        final Map<Long,Booking> bookingIds=new HashMap<>();
        final Map<String,List<Booking>> byAccountDay=new HashMap<>();
        Input(String base,List<Account> accounts,List<String> scope,List<Security> securities,
              List<SecurityTx> txs,List<SecurityDao.PricePoint> prices,List<SecurityTxValueOverride> overrides,
              List<Booking> bookings,List<FxRate> rates){
            this(base,accounts,scope,securities,txs,prices,overrides,bookings,rates,AccountHierarchy.empty(),Collections.emptyMap(),false);
        }
        Input(String base,List<Account> accounts,List<String> scope,List<Security> securities,
              List<SecurityTx> txs,List<SecurityDao.PricePoint> prices,List<SecurityTxValueOverride> overrides,
              List<Booking> bookings,List<FxRate> rates,AccountHierarchy hierarchy,Map<Long,Integer> assetClasses,boolean hierarchyExpected){
            this(base,accounts,scope,securities,txs,prices,overrides,bookings,rates,hierarchy,assetClasses,hierarchyExpected,Collections.emptyMap());
        }
        Input(String base,List<Account> accounts,List<String> scope,List<Security> securities,
              List<SecurityTx> txs,List<SecurityDao.PricePoint> prices,List<SecurityTxValueOverride> overrides,
              List<Booking> bookings,List<FxRate> rates,AccountHierarchy hierarchy,Map<Long,Integer> assetClasses,boolean hierarchyExpected,
              Map<String,String> corporateActions){
            this(base,accounts,scope,securities,txs,prices,overrides,bookings,rates,hierarchy,assetClasses,hierarchyExpected,corporateActions,Collections.emptyMap());
        }
        Input(String base,List<Account> accounts,List<String> scope,List<Security> securities,
              List<SecurityTx> txs,List<SecurityDao.PricePoint> prices,List<SecurityTxValueOverride> overrides,
              List<Booking> bookings,List<FxRate> rates,AccountHierarchy hierarchy,Map<Long,Integer> assetClasses,boolean hierarchyExpected,
              Map<String,String> corporateActions,Map<String,String> exclusions){
            this.exclusions=Collections.unmodifiableMap(new HashMap<>(exclusions));
            this.base=base;this.hierarchy=hierarchy;this.assetClasses=assetClasses;this.hierarchyExpected=hierarchyExpected;
            this.corporateActions=Collections.unmodifiableMap(new HashMap<>(corporateActions));
            this.scope=scope==null?null:new HashSet<>();
            if(scope!=null)for(String name:scope)this.scope.add(key(name));
            for(Account a:accounts)this.accounts.put(key(a.name),a);
            this.securities=securities;this.txs=txs;this.prices=prices;this.overrides=overrides;this.rates=rates;
            for(Booking b:bookings){
                bookingIds.put(b.id,b);
                byAccountDay.computeIfAbsent(key(b.account)+"\n"+day(b.createdAt),k->new ArrayList<>()).add(b);
            }
        }
        boolean selected(String depot){return scope==null||scope.contains(key(depot));}
        boolean baseCashAccount(String account){
            Account a=accounts.get(key(account));
            if(a!=null)return key(a.currency).isEmpty()||de.spahr.ausgaben.reporting.ReportCurrency.same(a.currency,base);
            String sourceCurrency=hierarchy.currency(account);
            return !sourceCurrency.isEmpty()&&de.spahr.ausgaben.reporting.ReportCurrency.same(sourceCurrency,base);
        }
    }

    private InvestmentInsightsData(String c,long now,List<SecurityRow> securities,Metrics portfolio,
                                   Metrics partialPortfolio,int partialIncluded,List<String> partialExcluded,InvestmentHoldings holdings,
                                   Metrics selectedPortfolio,int selectedIncluded,List<String> selectedExcluded,long selectedKnownValue,long excludedKnownValue){
        this.selectedPortfolio=selectedPortfolio;this.selectedIncluded=selectedIncluded;
        this.selectedExcluded=Collections.unmodifiableList(new ArrayList<>(selectedExcluded));
        this.selectedKnownValue=selectedKnownValue;this.excludedKnownValue=excludedKnownValue;
        this.currency=c;this.asOf=now;this.securities=Collections.unmodifiableList(new ArrayList<>(securities));this.portfolio=portfolio;
        this.holdings=holdings;
        this.partialPortfolio=partialPortfolio;this.partialIncluded=partialIncluded;
        this.partialExcluded=Collections.unmodifiableList(new ArrayList<>(partialExcluded));
    }
    private static String key(String s){return s==null?"":s.trim().toLowerCase(Locale.ROOT);}
    private static String secKey(String depot,String id){return key(depot)+"\n"+id;}
    private static long day(long ms){return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay();}
    private static final class Accumulator {
        long value,invested,proceeds,dividends;
        int assumedZeroMovements;
        final EnumSet<Issue> issues=EnumSet.noneOf(Issue.class);
        final List<Xirr.Flow> flows=new ArrayList<>();
        void cash(String action,long date,long value){
            if(action.equals("buy")||action.equals("add")) invested=Math.addExact(invested,Math.negateExact(value));
            else if(action.equals("dividend")) dividends=Math.addExact(dividends,value);
            else if(action.equals("sell")||action.equals("remove")) proceeds=Math.addExact(proceeds,value);
            if(value!=0)flows.add(new Xirr.Flow(day(date),value));
        }
        Metrics finish(){return new Metrics(value,invested,proceeds,dividends,issues,flows,assumedZeroMovements);}
        void merge(Accumulator a){
            value=Math.addExact(value,a.value);invested=Math.addExact(invested,a.invested);
            proceeds=Math.addExact(proceeds,a.proceeds);dividends=Math.addExact(dividends,a.dividends);
            issues.addAll(a.issues);flows.addAll(a.flows);assumedZeroMovements=Math.addExact(assumedZeroMovements,a.assumedZeroMovements);
        }
    }

    static InvestmentInsightsData compute(Input in,long now){
        Map<String,Security> securityByKey=new LinkedHashMap<>();
        Map<String,List<SecurityTx>> movements=new LinkedHashMap<>();
        Map<String,List<SecurityDao.PricePoint>> prices=new HashMap<>();
        for(Security s:in.securities)if(in.selected(s.depot))securityByKey.put(secKey(s.depot,s.kmyId),s);
        for(SecurityTx t:in.txs)if(t.date<=now&&in.selected(t.depot))
            movements.computeIfAbsent(secKey(t.depot,t.securityKmyId),k->new ArrayList<>()).add(t);
        for(SecurityDao.PricePoint p:in.prices)if(p.date<=now&&in.selected(p.depot))
            prices.computeIfAbsent(secKey(p.depot,p.kmyId),k->new ArrayList<>()).add(p);
        ArrayList<SecurityRow> rows=new ArrayList<>();
        Accumulator portfolio=new Accumulator(),partial=new Accumulator(),selected=new Accumulator();
        int selectedIncluded=0;long excludedKnownValue=0,selectedInternalTransfers=0;
        List<String> selectedExcluded=new ArrayList<>();
        int partialIncluded=0;
        List<String> partialExcluded=new ArrayList<>();
        Map<String,Integer> movementCounts=new HashMap<>();
        for(SecurityTx t:in.txs)if(t.date<=now&&in.selected(t.depot)&&CorporateActionPolicy.eligible(t))
            movementCounts.merge(CorporateActionPolicy.movementKey(t,in.hierarchy),1,Integer::sum);
        Set<Long> usedCashBookings=new HashSet<>();
        Set<SecurityTx> paired=pairedValuedTransfers(in,now);
        long internalTransferValue=0;
        // The imported movement is not a second booking: verify base-currency cash against
        // the linked ledger row or an unambiguous matching base-currency account entry.
        for(Map.Entry<String,List<SecurityTx>> entry:movements.entrySet()){
            List<SecurityTx> txs=entry.getValue();SecurityTx first=txs.get(0);
            Security s=securityByKey.get(entry.getKey());Accumulator a=new Accumulator();
            List<Movement> detail=new ArrayList<>();
            double shares=0;
            boolean hasInKind=false,unpaired=false;
            long securityInternalTransfers=0;
            String exclusion=first.securityKmyId.isEmpty()?null:in.exclusions.get(first.securityKmyId);
            for(SecurityTx t:txs){
                shares+=t.shares;
                String classificationKey=CorporateActionPolicy.movementKey(t,in.hierarchy);
                boolean canClassify=CorporateActionPolicy.eligible(t)&&movementCounts.getOrDefault(classificationKey,0)==1&&override(in,t)==null;
                String classification=canClassify?in.corporateActions.get(classificationKey):null;
                String action=key(CorporateActionPolicy.classify(t,canClassify,override(in,t),in.corporateActions,in.hierarchy));Long cash=null;
                boolean assumedZero=false;
                if(action.equals("buy")||action.equals("sell")||action.equals("dividend")){
                    if(t.netCents<0 || (action.equals("buy") && (t.shares<=0||t.netCents==0))
                            || (action.equals("sell")&&t.shares>=0)
                            || (action.equals("dividend")&&Math.abs(t.shares)>1e-8)){
                        a.issues.add(Issue.CASH_FLOW);
                    }else{
                        Booking b=matchingCash(in,t,s,usedCashBookings);
                        if(b!=null){
                            usedCashBookings.add(b.id);
                            cash=b.isIncome?b.amountCents:Math.negateExact(b.amountCents);
                            a.cash(action,t.date,cash);
                        }else{
                            // An imported movement already carries its actual net cash amount.
                            // A second matching bank-ledger row is not mandatory: that account
                            // may not have been imported in full, or have other same-day bookings.
                            // Retain the same-currency requirement for unlinked legacy records.
                            if(s!=null && de.spahr.ausgaben.reporting.ReportCurrency.same(s.currency,in.base) && in.baseCashAccount(t.moneyAccount)
                                    && !t.pending && t.bookingId==0){
                                cash=action.equals("buy")?Math.negateExact(t.netCents):t.netCents;
                                a.cash(action,t.date,cash);
                            }else a.issues.add(in.baseCashAccount(t.moneyAccount)?Issue.CASH_FLOW:Issue.CURRENCY);
                        }
                    }
                }else if(action.equals("reinvest")){
                    // Fees deducted within an imported reinvestment reduce the shares acquired,
                    // not external cash flow. A linked bank movement still requires reconciliation.
                    if(t.shares<=0||t.feeCents<0||t.pending||t.bookingId!=0||!key(t.moneyAccount).isEmpty())
                        a.issues.add(Issue.CASH_FLOW);
                    else cash=0L;
                }else if(action.equals("split")||action.equals("bonus")||action.equals("corporate_action")){
                    // Import stores the split's actual quantity change, not its ratio.
                    // Bonus and split movements are never external contributions.
                    if(!Double.isFinite(t.shares)||t.amountCents!=0||t.netCents!=0||t.feeCents!=0||
                            t.pending||t.bookingId!=0||!key(t.moneyAccount).isEmpty()||
                            (action.equals("bonus")&&t.shares<=0))a.issues.add(Issue.CASH_FLOW);
                    else cash=0L;
                }else if((action.equals("add")||action.equals("remove"))&&
                        CorporateActionPolicy.recordedZero(t,override(in,t),classification)){
                    // As-recorded zero flow is a disclosed assumption, not a missing cash value.
                    // Quantity still contributes to terminal market value.
                    cash=0L;assumedZero=true;a.assumedZeroMovements++;
                }else if(action.equals("add")||action.equals("remove")){
                    hasInKind=true;
                    Long value=override(in,t);
                    if(!paired.contains(t)){portfolio.issues.add(Issue.TRANSFER);unpaired=true;}
                    if(value==null||value<=0||(action.equals("add")?t.shares<=0:t.shares>=0)){
                        a.issues.add(Issue.TRANSFER);
                    }else{
                        cash=action.equals("add")?Math.negateExact(value):value;
                        a.cash(action,t.date,cash);
                        if(paired.contains(t)&&action.equals("add")){
                            internalTransferValue=Math.addExact(internalTransferValue,value);
                            securityInternalTransfers=Math.addExact(securityInternalTransfers,value);
                        }
                    }
                }else a.issues.add(Issue.UNSUPPORTED);
                detail.add(new Movement(t,action,cash,classificationKey,canClassify,classification,assumedZero));
            }
            boolean sold=Math.abs(shares)<=1e-8;
            long priceDate=0;double price=0;
            if(!Double.isFinite(shares)||shares< -1e-8)a.issues.add(Issue.UNSUPPORTED);
            else if(!sold){
                if(s==null)a.issues.add(Issue.PRICE);
                else {
                    List<SecurityDao.PricePoint> history=prices.get(entry.getKey());
                    if(history!=null)for(SecurityDao.PricePoint p:history)if(p.date>0&&p.date>=priceDate){
                        price=p.price;priceDate=p.date;
                    }
                    if(s.priceDate>0&&s.priceDate<=now&&s.priceDate>=priceDate){priceDate=s.priceDate;price=s.price;}
                    boolean same=de.spahr.ausgaben.reporting.ReportCurrency.same(s.currency,in.base);
                    // Foreign history is stored in the importer's base currency only if conversion
                    // succeeded. Require its original-price marker and a dated FX observation.
                    boolean verified=same||(s.origPrice>0&&priceDate==s.priceDate&&hasRate(in,s.currency,priceDate));
                    double cents=shares*price*100;
                    if(priceDate==0||!(price>0)||!Double.isFinite(cents)||cents>=Long.MAX_VALUE||!verified)
                        a.issues.add(Issue.PRICE);
                    else {a.value=Math.round(cents);if(a.value!=0)a.flows.add(new Xirr.Flow(day(now),a.value));}
                }
            }
            portfolio.merge(a);
            if(exclusion==null){
                selected.merge(a);selectedIncluded++;
                if(unpaired)selected.issues.add(Issue.TRANSFER);
                selectedInternalTransfers=Math.addExact(selectedInternalTransfers,securityInternalTransfers);
            }else{
                selectedExcluded.add((s==null?first.securityName:s.name)+" · "+first.depot);
                excludedKnownValue=Math.addExact(excludedKnownValue,a.value);
            }
            // Only complete, transfer-free securities enter the diagnostic subset.
            // Do not include one side of an internal transfer if the other side was excluded.
            // A mathematical failure of an individual XIRR is NOT an input-data failure.
            if(a.issues.isEmpty()&&!hasInKind){partial.merge(a);partialIncluded++;}
            else partialExcluded.add((s==null?first.securityName:s.name)+" · "+first.depot);
            detail.sort((x,y)->Long.compare(y.date,x.date));
            rows.add(new SecurityRow(first.depot,s==null?first.securityName:s.name,first.securityKmyId,sold,priceDate,a.finish(),detail,exclusion));
        }
        // Verified equal-and-opposite same-day transfer flows already cancel in XIRR.
        // Remove both gross legs from portfolio contributions/proceeds, not from individual rows.
        portfolio.invested=Math.subtractExact(portfolio.invested,internalTransferValue);
        portfolio.proceeds=Math.subtractExact(portfolio.proceeds,internalTransferValue);
        // Exclusions apply by source security ID across every depot, so both legs of a
        // verified same-security internal transfer remain included or excluded together.
        selected.invested=Math.subtractExact(selected.invested,selectedInternalTransfers);
        selected.proceeds=Math.subtractExact(selected.proceeds,selectedInternalTransfers);
        Metrics full=portfolio.finish();
        return new InvestmentInsightsData(in.base,now,rows,full,
                !full.complete()&&partialIncluded>0?partial.finish():null,
                partialIncluded,partialExcluded,InvestmentHoldings.compute(in,rows,now),
                !selectedExcluded.isEmpty()&&selectedIncluded>0?selected.finish():null,selectedIncluded,selectedExcluded,selected.value,excludedKnownValue);
    }

    /** Conservative pairing: same imported security, date, opposite quantities, distinct depots
     * and identical explicit valuations. Ambiguous or missing matches are never guessed. */
    private static Set<SecurityTx> pairedValuedTransfers(Input in,long now){
        List<SecurityTx> candidates=new ArrayList<>();
        Map<SecurityTx,Long> values=new IdentityHashMap<>();
        for(SecurityTx t:in.txs){
            if(t.date>now||!in.selected(t.depot)||t.pending||t.bookingId!=0||
                    !key(t.moneyAccount).isEmpty()||!Double.isFinite(t.shares)||
                    !(("add".equals(t.action)&&t.shares>0)||("remove".equals(t.action)&&t.shares<0)))continue;
            Long value=override(in,t);
            if(value!=null&&value>0){candidates.add(t);values.put(t,value);}
        }
        Map<SecurityTx,SecurityTx> unique=new IdentityHashMap<>();
        for(SecurityTx a:candidates){
            SecurityTx match=null;
            for(SecurityTx b:candidates){
                if(a==b||key(a.depot).equals(key(b.depot))||!a.securityKmyId.equals(b.securityKmyId)||
                        a.securityKmyId.isEmpty()||day(a.date)!=day(b.date)||
                        a.shares!=-b.shares||a.action.equals(b.action)||!values.get(a).equals(values.get(b)))continue;
                if(match!=null){match=null;break;}
                match=b;
            }
            if(match!=null)unique.put(a,match);
        }
        Set<SecurityTx> paired=Collections.newSetFromMap(new IdentityHashMap<>());
        for(Map.Entry<SecurityTx,SecurityTx> e:unique.entrySet())
            if(unique.get(e.getValue())==e.getKey())paired.add(e.getKey());
        return paired;
    }

    private static Booking matchingCash(Input in,SecurityTx t,Security s,Set<Long> used){
        if(!in.baseCashAccount(t.moneyAccount))return null;
        if(t.bookingId!=0){
            Booking b=in.bookingIds.get(t.bookingId);
            return validCash(t,b,s,used,true)?b:null;
        }
        List<Booking> list=in.byAccountDay.get(key(t.moneyAccount)+"\n"+day(t.date));
        if(list==null)return null;
        Booking found=null;
        for(Booking b:list)if(validCash(t,b,s,used,false)){
            if(found!=null)return null;
            found=b;
        }
        return found;
    }
    private static boolean validCash(SecurityTx t,Booking b,Security s,Set<Long> used,boolean linked){
        if(b==null||used.contains(b.id)||!key(b.account).equals(key(t.moneyAccount))
                ||day(b.createdAt)!=day(t.date)||b.amountCents!=t.netCents
                ||b.isIncome==t.action.equals("buy"))return false;
        if(linked)return true;
        if(t.action.equals("dividend"))return !b.isTransfer;
        return b.isTransfer && (key(b.transferAccount).equals(key(t.securityName))
                ||(s!=null&&key(b.transferAccount).equals(key(s.name))));
    }
    private static Long override(Input in,SecurityTx t){
        for(SecurityTxValueOverride o:in.overrides)if(key(o.depot).equals(key(t.depot))
                &&o.securityKmyId.equals(t.securityKmyId)&&o.date==t.date&&o.action.equals(t.action)&&o.shares==t.shares)
            return o.amountCents;
        return null;
    }
    private static boolean hasRate(Input in,String from,long date){
        for(FxRate r:in.rates)if(r.date<=date&&r.rate>0&&Double.isFinite(r.rate)&&
                ((key(r.fromCur).equals(key(from))&&key(r.toCur).equals(key(in.base)))||
                 (key(r.toCur).equals(key(from))&&key(r.fromCur).equals(key(in.base)))))return true;
        return false;
    }
}
