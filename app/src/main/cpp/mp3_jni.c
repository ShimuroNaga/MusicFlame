/* Puente entre Mp3Encoder.kt y LAME (LGPL). */
#include <jni.h>
#include <stdint.h>
#include "lame.h"

#define FN(name) Java_com_music_musicflame_audio_Mp3Encoder_##name

JNIEXPORT jlong JNICALL FN(nativeInit)(JNIEnv *env, jobject self, jint rate, jint channels, jint kbps) {
    lame_t l = lame_init();
    if (!l) return 0;
    lame_set_in_samplerate(l, rate);
    lame_set_num_channels(l, channels);
    lame_set_mode(l, channels == 1 ? MONO : JOINT_STEREO);
    lame_set_brate(l, kbps);
    lame_set_quality(l, 5);
    lame_set_write_id3tag_automatic(l, 0); /* las etiquetas las escribe jaudiotagger */
    if (lame_init_params(l) < 0) { lame_close(l); return 0; }
    return (jlong) (intptr_t) l;
}

/* pcm: 16 bits intercalado; frames = muestras por canal. */
JNIEXPORT jint JNICALL FN(nativeEncode)(JNIEnv *env, jobject self, jlong handle, jshortArray pcm, jint frames, jbyteArray out) {
    lame_t l = (lame_t) (intptr_t) handle;
    jint size = (*env)->GetArrayLength(env, out);
    jshort *in = (*env)->GetShortArrayElements(env, pcm, NULL);
    jbyte *buf = (*env)->GetByteArrayElements(env, out, NULL);
    int n = -1;
    if (in && buf) {
        n = lame_get_num_channels(l) == 1
            ? lame_encode_buffer(l, in, in, frames, (unsigned char *) buf, size)
            : lame_encode_buffer_interleaved(l, in, frames, (unsigned char *) buf, size);
    }
    if (in) (*env)->ReleaseShortArrayElements(env, pcm, in, JNI_ABORT);
    if (buf) (*env)->ReleaseByteArrayElements(env, out, buf, 0);
    return n;
}

JNIEXPORT jint JNICALL FN(nativeFlush)(JNIEnv *env, jobject self, jlong handle, jbyteArray out) {
    lame_t l = (lame_t) (intptr_t) handle;
    jint size = (*env)->GetArrayLength(env, out);
    jbyte *buf = (*env)->GetByteArrayElements(env, out, NULL);
    if (!buf) return -1;
    int n = lame_encode_flush(l, (unsigned char *) buf, size);
    (*env)->ReleaseByteArrayElements(env, out, buf, 0);
    return n;
}

/* Cabecera Info/Xing (duración exacta): va al inicio del archivo, encima del primer cuadro. */
JNIEXPORT jint JNICALL FN(nativeInfoFrame)(JNIEnv *env, jobject self, jlong handle, jbyteArray out) {
    lame_t l = (lame_t) (intptr_t) handle;
    jint size = (*env)->GetArrayLength(env, out);
    jbyte *buf = (*env)->GetByteArrayElements(env, out, NULL);
    if (!buf) return 0;
    size_t n = lame_get_lametag_frame(l, (unsigned char *) buf, (size_t) size);
    (*env)->ReleaseByteArrayElements(env, out, buf, 0);
    return n <= (size_t) size ? (jint) n : 0;
}

JNIEXPORT void JNICALL FN(nativeClose)(JNIEnv *env, jobject self, jlong handle) {
    lame_close((lame_t) (intptr_t) handle);
}
