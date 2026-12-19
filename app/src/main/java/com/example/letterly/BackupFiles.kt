package com.example.letterly

import android.net.Uri
import android.widget.ScrollView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Single portable format across all supported devices, including API 23. */
internal object BackupCodec {
    private val magic="Letterly01".toByteArray()
    const val LIMIT=8*1024*1024
    fun transform(bytes:ByteArray,password:CharArray,encrypt:Boolean):ByteArray {
        val prefix=magic.size+28
        require(bytes.size<=LIMIT && (if(encrypt) bytes.size<=LIMIT-prefix-16 else
            bytes.size>=prefix+16 && bytes.copyOf(magic.size).contentEquals(magic)))
        val header=if(encrypt) magic+ByteArray(28).also { SecureRandom().nextBytes(it) } else bytes.copyOf(prefix)
        val key=PBEKeySpec(password,header.copyOfRange(magic.size,prefix-12),1300000,128)
        val material=try { SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(key).encoded }
            finally { key.clearPassword() }
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        try {
            cipher.init(if(encrypt) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE,
                SecretKeySpec(material,"AES"),GCMParameterSpec(128,header.copyOfRange(prefix-12,prefix)))
        } finally { material.fill(0) }
        cipher.updateAAD(header)
        return if(encrypt) header+cipher.doFinal(bytes) else cipher.doFinal(bytes,prefix,bytes.size-prefix)
    }
}

internal class BackupFiles(private val host:Letterly) {
    private val create=host.registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
        it?.let { uri -> prompt(uri,true) }
    }
    private val open=host.registerForActivityResult(ActivityResultContracts.OpenDocument()) {
        it?.let { uri -> prompt(uri,false) }
    }
    private val groups=listOf("personal","library","reviews","appearance")
    fun choose() {
        MaterialAlertDialogBuilder(host).setTitle("Backup and restore")
            .setMessage("Choose a file location. Backups are encrypted and exclude the installed dictionary. Keep your passphrase safe. It cannot be recovered.")
            .setPositiveButton("Create") { _,_ -> create.launch("Letterly.backup") }
            .setNeutralButton("Restore") { _,_ -> open.launch(arrayOf("*/*")) }
            .setNegativeButton("Cancel",null).show()
    }
    private fun prompt(uri:Uri,writing:Boolean) {
        val body=host.column(16)
        fun check(label:String,on:Boolean=true)=android.widget.CheckBox(host).apply {
            text=label
            isChecked=on
            minHeight=host.dp(48)
            body.addView(this)
        }
        val checks=listOf("My words and examples","Saved items and history","Review progress","Appearance").map { check(it) }
        val replace=if(writing) null else check("Replace conflicting personal words, examples and settings",false)
        if(!writing) body.label("Lists merge. Built-in words are protected. Select replace to update existing settings.",14)
        fun secret(title:String)=body.field(title,"").apply {
            inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSaveEnabled=false
        }
        val password=secret("Passphrase · 10+ characters")
        val again=if(writing) secret("Repeat passphrase") else null
        val dialog=MaterialAlertDialogBuilder(host).setTitle(if(writing) "Create backup" else "Restore backup")
            .setView(ScrollView(host).apply { addView(body) }).setNegativeButton("Cancel",null)
            .setPositiveButton(if(writing) "Encrypt" else "Restore",null).show()
        dialog.getButton(-1).setOnClickListener {
            val chosen=groups.filterIndexed { i,_ -> checks[i].isChecked }
            val pass=password.text.toString()
            if(chosen.isEmpty() || pass.length<10 || (writing && pass!=again?.text.toString())) {
                password.error="Select data and check your passphrase"
                return@setOnClickListener
            }
            val overwrite=replace?.isChecked==true
            val key=pass.toCharArray()
            dialog.dismiss()
            val busy=MaterialAlertDialogBuilder(host).setTitle(if(writing) "Encrypting backup…" else "Checking backup…")
                .setView(host.column(12).apply { loader(56) }).setCancelable(false).show()
            host.lifecycleScope.launch {
                try {
                    val result=withContext(Dispatchers.IO) {
                        check(host.vm.ready)
                        if(writing) {
                            val data=JSONObject()
                            for(name in chosen) data.put(name,if(name=="personal") host.vm.words.snapshot()
                                else JSONObject(host.getSharedPreferences(name,0).all))
                            val output=BackupCodec.transform(data.toString().toByteArray(),key,true)
                            checkNotNull(host.contentResolver.openOutputStream(uri,"wt")).use { it.write(output) }
                            "Backup created"
                        } else {
                            val bytes=ByteArrayOutputStream()
                            checkNotNull(host.contentResolver.openInputStream(uri)).use { input ->
                                val buffer=ByteArray(8192)
                                while(true) {
                                    val n=input.read(buffer)
                                    if(n<0) break
                                    require(bytes.size()+n<=BackupCodec.LIMIT)
                                    bytes.write(buffer,0,n)
                                }
                            }
                            val data=JSONObject(String(BackupCodec.transform(bytes.toByteArray(),key,false),Charsets.UTF_8))
                            restore(data,chosen,overwrite)
                        }
                    }
                    if(!writing) {
                        host.vm.library.restored()
                        host.refreshFavorites()
                        host.recreate()
                    }
                    Toast.makeText(host,result,Toast.LENGTH_LONG).show()
                } catch(e:CancellationException) { throw e }
                catch(_:Exception) {
                    Toast.makeText(host,if(writing) "Cannot write file. Check storage and the 8 MB limit."
                        else "Restore failed. Check the file and passphrase.",Toast.LENGTH_LONG).show()
                } finally { key.fill(' '); busy.dismiss() }
            }
        }
    }

    private fun restore(data:JSONObject,chosen:List<String>,overwrite:Boolean):String {
        val selected=chosen.filter { data.has(it) }
        require(selected.isNotEmpty())
        val edits=selected.filter { it!="personal" }.map { name ->
            val prefs=host.getSharedPreferences(name,0)
            val edit=prefs.edit()
            val group=data.getJSONObject(name)
            for(key in group.keys()) {
                if(name=="library") {
                    require(key in setOf("favorites","history","patterns","collections","meanings") || key.startsWith("group:"))
                    val items=JSONArray(group.getString(key))
                    val incoming=List(items.length()) { items.getString(it) }
                    when(key) {
                        "history","patterns" -> incoming.forEach { val q=decode(it); require(q.part in parts.indices && q.tier in 0..2 && q.positions.size<=MAX_LETTERS) }
                        "meanings" -> incoming.forEach { require(JSONArray(it).length()==4) }
                    }
                    val merged=(host.vm.library.list(key)+incoming).distinct()
                    edit.putString(key,JSONArray(if(key=="history") merged.take(50) else merged).toString())
                } else if(overwrite || !prefs.contains(key)) {
                    if(name=="appearance") require(key in setOf("reduce","night","font","palette","skin","animation"))
                    if(name=="appearance" && key=="animation") require(group.getInt(key) in MotionStyle.entries.indices)
                    if(name=="appearance" && key=="reduce") edit.putBoolean(key,group.getBoolean(key))
                    else if(name=="appearance" && key=="skin") edit.putString(key,Skin.parse(group.getString(key)).copy(photo="").code())
                    else edit.putInt(key,group.getInt(key))
                }
            }
            edit
        }
        val skipped=if("personal" in selected) host.vm.words.importPersonal(data.getJSONObject("personal"),overwrite) else 0
        edits.forEach { check(it.commit()) }
        return "Restored ${selected.size} sections · $skipped existing words skipped"
    }
}
