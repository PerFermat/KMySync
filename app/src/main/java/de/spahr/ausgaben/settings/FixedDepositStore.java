package de.spahr.ausgaben.settings;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.time.LocalDate;
import java.util.*;
import de.spahr.ausgaben.reporting.FixedDeposit;

/** Small profile-local register, included in the existing profile settings backup. */
public final class FixedDepositStore {
    public static final String PREFS="ausgaben_fd";
    private final SharedPreferences prefs;
    private final String key;
    public FixedDepositStore(Context context){
        this(context,new ProfileManager(context).getActiveProfileId());
    }
    public FixedDepositStore(Context context,String profileId){
        prefs=context.getApplicationContext().getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        key="p_"+profileId+"_register";
    }
    public List<FixedDeposit> read(){
        try{
            JSONArray array=new JSONArray(prefs.getString(key,"[]"));
            List<FixedDeposit> out=new ArrayList<>();
            for(int i=0;i<array.length();i++){
                JSONObject o=array.getJSONObject(i);
                out.add(new FixedDeposit(o.getString("id"),o.getString("bank"),o.getString("holder"),
                    o.getString("reference"),o.optString("account"),o.getString("currency"),o.getLong("principal"),
                    LocalDate.parse(o.getString("start")),LocalDate.parse(o.getString("maturity")),
                    o.isNull("rate")?null:FixedDeposit.decimal(o.getString("rate")),
                    FixedDeposit.Method.valueOf(o.getString("method")),
                    o.isNull("maturityAmount")?null:o.getLong("maturityAmount"),
                    o.isNull("tax")?null:o.getLong("tax"),o.getBoolean("settled"),o.getBoolean("reminder"),o.getInt("leadDays"),
                    o.optString("accountKey"),o.optString("accountSource")));
            }
            out.sort(Comparator.comparing((FixedDeposit f)->f.settled).thenComparing(f->f.maturity));
            return out;
        }catch(JSONException|RuntimeException e){throw new IllegalStateException("Invalid deposit register",e);}
    }
    public void save(List<FixedDeposit> rows){
        JSONArray array=new JSONArray();
        Set<String> ids=new HashSet<>();
        try{
            for(FixedDeposit f:rows){
                if(!ids.add(f.id))throw new IllegalArgumentException("Duplicate ID");
                JSONObject o=new JSONObject();
                o.put("id",f.id).put("bank",f.bank).put("holder",f.holder).put("reference",f.reference)
                    .put("account",f.account).put("accountKey",f.accountKey).put("accountSource",f.accountSource)
                    .put("currency",f.currency).put("principal",f.principal)
                    .put("start",f.start.toString()).put("maturity",f.maturity.toString())
                    .put("rate",f.rate==null?JSONObject.NULL:f.rate.toPlainString()).put("method",f.method.name())
                    .put("maturityAmount",f.maturityAmount==null?JSONObject.NULL:f.maturityAmount)
                    .put("tax",f.taxWithheld==null?JSONObject.NULL:f.taxWithheld)
                    .put("settled",f.settled).put("reminder",f.reminder).put("leadDays",f.leadDays);
                array.put(o);
            }
            // Small user-authored register: confirm durable save before reporting success.
            if(!prefs.edit().putString(key,array.toString()).commit())throw new IllegalStateException("Save failed");
        }catch(JSONException e){throw new IllegalStateException("Save failed",e);}
    }
}
