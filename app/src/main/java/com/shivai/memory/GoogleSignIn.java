package com.shivai.memory;

import android.app.Activity;
import android.os.CancellationSignal;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.NoCredentialException;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import java.util.concurrent.Executors;

/** "Continue with Google": Android's account picker, then a Firebase sign-in with that account. */
final class GoogleSignIn {
    private GoogleSignIn(){}
    static boolean available(){return Server.configured()&&!BuildConfig.GOOGLE_WEB_CLIENT_ID.isEmpty();}
    static void start(Activity a,EventsCloud.Done<FirebaseUser> ok,EventsCloud.Failed no){
        GetSignInWithGoogleOption option=new GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).build();
        GetCredentialRequest request=new GetCredentialRequest.Builder().addCredentialOption(option).build();
        CredentialManager.create(a).getCredentialAsync(a,request,new CancellationSignal(),Executors.newSingleThreadExecutor(),
            new CredentialManagerCallback<GetCredentialResponse,GetCredentialException>(){
                @Override public void onResult(GetCredentialResponse r){
                    Credential c=r.getCredential();
                    if(!(c instanceof CustomCredential)||!GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(c.getType())){a.runOnUiThread(()->no.failed("Choose a Google account to continue."));return;}
                    GoogleIdTokenCredential g=GoogleIdTokenCredential.createFrom(c.getData());
                    a.runOnUiThread(()->FirebaseAuth.getInstance().signInWithCredential(GoogleAuthProvider.getCredential(g.getIdToken(),null))
                        .addOnSuccessListener(x->{
                            FirebaseUser u=x.getUser();
                            // First sign-in: start the profile with the Google name.
                            String name=u.getDisplayName()==null||u.getDisplayName().isEmpty()?"Guest":u.getDisplayName();
                            EventsCloud.profile(u.getUid(),p->{if(p.name.isEmpty())EventsCloud.saveProfile(name,"","","",y->{},m->{});});
                            ok.ok(u);
                        })
                        .addOnFailureListener(e->no.failed("Google sign-in did not finish. Check the internet connection and try again.")));
                }
                @Override public void onError(GetCredentialException e){
                    String m=e instanceof GetCredentialCancellationException?null
                        :e instanceof NoCredentialException?"No Google account on this phone. Add one in Android Settings > Accounts, or use email instead."
                        :"Google sign-in is not available right now. Try again, or use email instead.";
                    if(m!=null)a.runOnUiThread(()->no.failed(m));
                }
            });
    }
}
