/* SPDX-License-Identifier: GPL-3.0-only */
#include <jni.h>
#include <stdbool.h>
#include "LibreOfficeKit/LibreOfficeKit.h"

/* Use the stable LOK interface with non-interactive loading and restricted macros. */
JNIEXPORT jobject JNICALL
Java_com_ccs_documentreader_reader_NativeOfficeOptions_loadDocument(
    JNIEnv *env, jclass unused, jobject handle, jstring path) {
    (void)unused;
    LibreOfficeKit *office = (*env)->GetDirectBufferAddress(env, handle);
    if (!office || !office->pClass || !LIBREOFFICEKIT_HAS(office, documentLoadWithOptions)) {
        jclass error = (*env)->FindClass(env, "java/io/IOException");
        if (error) (*env)->ThrowNew(env, error, "LibreOffice loading options are unavailable");
        return NULL;
    }
    const char *filename = (*env)->GetStringUTFChars(env, path, NULL);
    if (!filename) return NULL;
    LibreOfficeKitDocument *document = office->pClass->documentLoadWithOptions(
        office, filename, "Batch=true,MacroSecurityLevel=3,EnableMacrosExecution=false");
    (*env)->ReleaseStringUTFChars(env, path, filename);
    if (!document) return NULL;
    return (*env)->NewDirectByteBuffer(env, document, sizeof(LibreOfficeKitDocument));
}
