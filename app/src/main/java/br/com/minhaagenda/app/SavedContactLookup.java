package br.com.minhaagenda.app;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract.PhoneLookup;

/** Optional Android Contacts query. Never lists contacts or retains results. */
final class SavedContactLookup {
    static String findName(Context context,String phone){
        if(context.checkSelfPermission(Manifest.permission.READ_CONTACTS)!=PackageManager.PERMISSION_GRANTED)return null;
        String expected=SavedContactRules.canonical(phone);
        if(expected==null)return null;
        Uri uri=Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI,Uri.encode("+"+expected));
        SavedContactRules.Selection candidates=new SavedContactRules.Selection();
        try(Cursor c=context.getContentResolver().query(uri,
                new String[]{PhoneLookup.DISPLAY_NAME,PhoneLookup.NORMALIZED_NUMBER,PhoneLookup.NUMBER},
                null,null,null)){
            if(c==null)return null;
            int count=0;
            while(c.moveToNext()){
                if(++count>30)return null; // do not guess when results are excessive
                candidates.add("+"+expected,c.getString(1),c.getString(2),c.getString(0));
            }
            return candidates.unique();
        }catch(RuntimeException ignored){return null;}
        finally{candidates.clear();}
    }
}
