package com.example.contact_app_recycler_view

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.ContactsContract
import android.view.LayoutInflater
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity(), ContactAdapter.OnContactActionListener {
    private lateinit var etName: EditText
    private lateinit var etPhone: EditText
    private lateinit var btnSave: Button
    private lateinit var btnLoadContacts: Button
    private lateinit var btnSort: Button
    private lateinit var etSearch: EditText
    private lateinit var recyclerViewContacts: RecyclerView

    private lateinit var contactAdapter: ContactAdapter
    private val allContacts = mutableListOf<Contact>()
    private val displayedContacts = mutableListOf<Contact>()

    private var newContactImageUri: android.net.Uri? = null
    private var editContactImageUri: android.net.Uri? = null
    private var activeEditImageView: android.widget.ImageView? = null

    private val pickNewContactImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: android.net.Uri? ->
        uri?.let {
            newContactImageUri = it
            findViewById<android.widget.ImageView>(R.id.ivAddPfp).setImageURI(it)
        }
    }

    private val pickEditImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: android.net.Uri? ->
        uri?.let {
            editContactImageUri = it
            activeEditImageView?.setImageURI(it)
        }
    }

    // for contact loading permission request
    private val requestContactsPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) {
                loadContactsFromPhone()
            } else {
                Toast.makeText(this, "Contacts permission denied", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        // Initialize UI components
        etName = findViewById(R.id.etName)
        etPhone = findViewById(R.id.etPhone)
        btnSave = findViewById(R.id.btnSave)
        btnLoadContacts = findViewById(R.id.btnLoadContacts)
        btnSort = findViewById(R.id.btnSort)
        etSearch = findViewById(R.id.etSearch)
        recyclerViewContacts = findViewById(R.id.recyclerViewContacts)

        val ivAddPfp = findViewById<android.widget.ImageView>(R.id.ivAddPfp)
        ivAddPfp.setOnClickListener {
            pickNewContactImage.launch("image/*")
        }

        etSearch.addTextChangedListener(object: android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                filterContacts(s.toString())
            }
        })

        val rootView = findViewById<android.view.View>(R.id.main)
        val baseStart = rootView.paddingStart
        val baseTop = rootView.paddingTop
        val baseEnd = rootView.paddingEnd
        val baseBottom = rootView.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(rootView) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPaddingRelative(
                baseStart + systemBars.left,
                baseTop + systemBars.top,
                baseEnd + systemBars.right,
                baseBottom + systemBars.bottom
            )
            insets
        }

        // Setup RecyclerView
        contactAdapter = ContactAdapter(displayedContacts, this)
        recyclerViewContacts.layoutManager = LinearLayoutManager(this)
        recyclerViewContacts.adapter = contactAdapter

        // Button Click Listeners
        btnSave.setOnClickListener {
            saveContact()
        }

        btnLoadContacts.setOnClickListener {
            checkPermissionAndLoadContacts()
        }

        btnSort.setOnClickListener {
            sortContactsAlphabetically()
        }
    }

    private fun saveContact() {
        val name = etName.text.toString().trim()
        val phone = etPhone.text.toString().trim()

        if (!validateInputs(name, phone, etName, etPhone)) {
            return
        }

        val newContact = Contact(name, phone, newContactImageUri?.toString())
        allContacts.add(newContact)
        filterContacts(etSearch.text.toString())
        if (displayedContacts.isNotEmpty()) {
            recyclerViewContacts.scrollToPosition(displayedContacts.size - 1)
        }

        Toast.makeText(this, "Contact saved successfully", Toast.LENGTH_SHORT).show()

        etName.text.clear()
        etPhone.text.clear()
        etName.requestFocus()
        newContactImageUri = null
        findViewById<android.widget.ImageView>(R.id.ivAddPfp).setImageResource(R.drawable.ic_default_pfp)
    }

    private fun validateInputs(name: String, phone: String, nameInput: EditText, phoneInput: EditText): Boolean {
        var isValid = true

        if (name.isEmpty()) {
            nameInput.error = "Name is required"
            isValid = false
        }

        if (phone.isEmpty()) {
            phoneInput.error = "Phone number is required"
            isValid = false
        } else if (phone.length < 10 || !phone.all { it.isDigit() || it == '+' }) {
            phoneInput.error = "Enter valid phone number"
            isValid = false
        }

        return isValid
    }

    override fun onItemClick(position: Int) {
        val contact = displayedContacts[position]
        Toast.makeText(this, "Contact: ${contact.name}\nPhone: ${contact.phone}", Toast.LENGTH_SHORT).show()
    }

    override fun onEditClick(position: Int) {
        showEditDialog(position)
    }

    override fun onDeleteClick(position: Int) {
        showDeleteDialog(position)
    }

    private fun showDeleteDialog(position: Int) {
        AlertDialog.Builder(this)
            .setTitle("Delete Contact")
            .setMessage("Are you sure you want to delete this contact?")
            .setPositiveButton("Yes") { _, _ ->
                val contactToDelete = displayedContacts[position]
                allContacts.remove(contactToDelete)
                displayedContacts.removeAt(position)
                contactAdapter.notifyItemRemoved(position)
                contactAdapter.notifyItemRangeChanged(position, displayedContacts.size)
                Toast.makeText(this, "Contact deleted", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("No", null)
            .show()
    }

    private fun checkPermissionAndLoadContacts() {
        when {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.READ_CONTACTS
            ) == PackageManager.PERMISSION_GRANTED -> {
                loadContactsFromPhone()
            }
            shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS) -> {
                AlertDialog.Builder(this)
                    .setTitle("Permission Required")
                    .setMessage("This app needs permission to read your contacts to display them.")
                    .setPositiveButton("Grant") { _, _ ->
                        requestContactsPermission.launch(Manifest.permission.READ_CONTACTS)
                    }
                    .setNegativeButton("Deny", null)
                    .show()
            }
            else -> {
                requestContactsPermission.launch(Manifest.permission.READ_CONTACTS)
            }
        }
    }

    private fun loadContactsFromPhone() {
        val loadedContacts = mutableListOf<Contact>()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.PHOTO_URI
        )

        val cursor = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
        )

        cursor?.use {
            val nameIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val phoneIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val photoUriIndex = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)

            while (it.moveToNext()) {
                val name = it.getString(nameIndex) ?: ""
                val phone = it.getString(phoneIndex) ?: ""
                val photoUri = if (photoUriIndex != -1) it.getString(photoUriIndex) else null

                if (name.isNotBlank() && phone.isNotBlank()) {
                    loadedContacts.add(Contact(name, phone, photoUri))
                }
            }
        }

        if (loadedContacts.isEmpty()) {
            Toast.makeText(this, "No contacts found on your phone", Toast.LENGTH_SHORT).show()
            return
        }
        allContacts.addAll(loadedContacts)
        filterContacts(etSearch.text.toString())

        Toast.makeText(this, "${loadedContacts.size} contacts loaded", Toast.LENGTH_SHORT).show()
    }

    private fun showEditDialog(position: Int) {
        val dialogView = LayoutInflater.from(this).inflate(R.layout.activity_dialog_edit_item, null)
        val etEditName = dialogView.findViewById<EditText>(R.id.etEditName)
        val etEditPhone = dialogView.findViewById<EditText>(R.id.etEditPhone)
        val ivEditPfp = dialogView.findViewById<android.widget.ImageView>(R.id.ivEditPfp)
        val btnRemovePfp = dialogView.findViewById<Button>(R.id.btnRemovePfp)

        val contact = displayedContacts[position]
        etEditName.setText(contact.name)
        etEditPhone.setText(contact.phone)

        editContactImageUri = contact.imageUri?.let { android.net.Uri.parse(it) }
        if (editContactImageUri != null) {
            ivEditPfp.setImageURI(editContactImageUri)
        } else {
            ivEditPfp.setImageResource(R.drawable.ic_default_pfp)
        }

        ivEditPfp.setOnClickListener {
            activeEditImageView = ivEditPfp
            pickEditImage.launch("image/*")
        }

        btnRemovePfp.setOnClickListener {
            editContactImageUri = null
            ivEditPfp.setImageResource(R.drawable.ic_default_pfp)
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("Edit Contact")
            .setView(dialogView)
            .setPositiveButton("Update", null)
            .setNegativeButton("Cancel", null)
            .setOnDismissListener { activeEditImageView = null }
            .create()

        dialog.show()

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val updatedName = etEditName.text.toString().trim()
            val updatedPhone = etEditPhone.text.toString().trim()

            if (validateInputs(updatedName, updatedPhone, etEditName, etEditPhone)) {
                contact.name = updatedName
                contact.phone = updatedPhone
                contact.imageUri = editContactImageUri?.toString()
                
                filterContacts(etSearch.text.toString())
                
                Toast.makeText(this, "Contact updated", Toast.LENGTH_SHORT).show()
                dialog.dismiss()
            }
        }
    }

    private fun sortContactsAlphabetically() {
        allContacts.sortBy { it.name.lowercase() }
        filterContacts(etSearch.text.toString())
        Toast.makeText(this, "Contacts sorted alphabetically", Toast.LENGTH_SHORT).show()
    }

    private fun filterContacts(query: String) {
        displayedContacts.clear()

        if (query.isEmpty()) {
            displayedContacts.addAll(allContacts)
        } else {
            val lowercaseQuery = query.lowercase()
            for (contact in allContacts) {
                if (contact.name.lowercase().contains(lowercaseQuery) ||
                    contact.phone.replace(" ", "").contains(query)
                ) {
                    displayedContacts.add(contact)
                }
            }
        } 

        contactAdapter.notifyDataSetChanged()

    }

}