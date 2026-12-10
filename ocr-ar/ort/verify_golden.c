// Runs the OCR line model on the golden input through the ONNX Runtime C API and writes the
// output tensor to a raw float32 file. It is built against a minimal ONNX Runtime that only
// contains the operators listed in the config emitted during ORT model conversion, so a successful run is proof that the
// reduced runtime can load and execute this model, and the tensor it writes is what the compare
// step checks against the reference.
//
// usage: verify_golden <model.ort> <input.f32> <out.f32>

#include <stdio.h>
#include <stdlib.h>
#include <time.h>

#include "onnxruntime_c_api.h"

static const OrtApi* g_ort = NULL;

#define CHECK(expr)                                                       \
    do {                                                                  \
        OrtStatus* st__ = (expr);                                         \
        if (st__ != NULL) {                                               \
            fprintf(stderr, "%s failed: %s\n", #expr,                     \
                    g_ort->GetErrorMessage(st__));                        \
            g_ort->ReleaseStatus(st__);                                   \
            return 1;                                                     \
        }                                                                 \
    } while (0)

static void* read_file(const char* path, size_t* size) {
    FILE* f = fopen(path, "rb");
    if (f == NULL) {
        perror(path);
        exit(2);
    }
    if (fseek(f, 0, SEEK_END) != 0) { perror(path); exit(2); }
    long n = ftell(f);
    rewind(f);
    void* buf = malloc((size_t)n);
    if (fread(buf, 1, (size_t)n, f) != (size_t)n) {
        fprintf(stderr, "short read: %s\n", path);
        exit(2);
    }
    fclose(f);
    *size = (size_t)n;
    return buf;
}

int main(int argc, char** argv) {
    if (argc != 4) {
        fprintf(stderr, "usage: %s model.ort input.f32 out.f32\n", argv[0]);
        return 2;
    }
    g_ort = OrtGetApiBase()->GetApi(ORT_API_VERSION);
    if (g_ort == NULL) {
        fprintf(stderr, "ONNX Runtime API version %d not supported\n", ORT_API_VERSION);
        return 2;
    }
    printf("onnxruntime_api_version %d\n", ORT_API_VERSION);

    OrtEnv* env = NULL;
    OrtSession* session = NULL;
    OrtSessionOptions* opts = NULL;
    OrtAllocator* alloc = NULL;
    OrtMemoryInfo* mem = NULL;
    OrtValue* input = NULL;
    OrtValue* output = NULL;
    OrtTensorTypeAndShapeInfo* info = NULL;

    CHECK(g_ort->CreateEnv(ORT_LOGGING_LEVEL_WARNING, "golden", &env));
    CHECK(g_ort->CreateSessionOptions(&opts));
    CHECK(g_ort->SetIntraOpNumThreads(opts, 1));
    CHECK(g_ort->CreateSession(env, argv[1], opts, &session));
    CHECK(g_ort->GetAllocatorWithDefaultOptions(&alloc));

    char* in_name = NULL;
    char* out_name = NULL;
    CHECK(g_ort->SessionGetInputName(session, 0, alloc, &in_name));
    CHECK(g_ort->SessionGetOutputName(session, 0, alloc, &out_name));
    printf("input_name %s\noutput_name %s\n", in_name, out_name);

    size_t bytes = 0;
    void* data = read_file(argv[2], &bytes);
    const int64_t dims[4] = {1, 1, 32, 232};
    CHECK(g_ort->CreateCpuMemoryInfo(OrtArenaAllocator, OrtMemTypeDefault, &mem));
    CHECK(g_ort->CreateTensorWithDataAsOrtValue(mem, data, bytes, dims, 4,
                                                ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT, &input));

    const char* in_names[1] = {in_name};
    const char* out_names[1] = {out_name};
    const OrtValue* in_values[1] = {input};

    CHECK(g_ort->Run(session, NULL, in_names, in_values, 1, out_names, 1, &output));
    g_ort->ReleaseValue(output);
    output = NULL;

    const int runs = 50;
    struct timespec t0;
    struct timespec t1;
    clock_gettime(CLOCK_MONOTONIC, &t0);
    for (int i = 0; i < runs; ++i) {
        CHECK(g_ort->Run(session, NULL, in_names, in_values, 1, out_names, 1, &output));
        if (i + 1 < runs) {
            g_ort->ReleaseValue(output);
            output = NULL;
        }
    }
    clock_gettime(CLOCK_MONOTONIC, &t1);
    double ms = ((double)(t1.tv_sec - t0.tv_sec) * 1e3 +
                 (double)(t1.tv_nsec - t0.tv_nsec) / 1e6) / (double)runs;
    printf("inference_ms_per_run %.3f (mean of %d runs, 1 thread)\n", ms, runs);

    CHECK(g_ort->GetTensorTypeAndShape(output, &info));
    size_t count = 0;
    CHECK(g_ort->GetTensorShapeElementCount(info, &count));
    int64_t odims[8];
    size_t ndim = 0;
    CHECK(g_ort->GetDimensionsCount(info, &ndim));
    if (ndim != 3) {
        fprintf(stderr, "expected 3 output dimensions, got %zu\n", ndim);
        return 2;
    }
    CHECK(g_ort->GetDimensions(info, odims, ndim));
    if (odims[0] != 1 || odims[1] != 58 || odims[2] != 136) {
        fprintf(stderr, "output tensor does not match the golden shape\n");
        return 2;
    }
    printf("output_dims");
    for (size_t i = 0; i < ndim; ++i) {
        printf(" %lld", (long long)odims[i]);
    }
    printf("\noutput_elems %zu\n", count);

    float* odata = NULL;
    CHECK(g_ort->GetTensorMutableData(output, (void**)&odata));
    FILE* of = fopen(argv[3], "wb");
    if (of == NULL) {
        perror(argv[3]);
        return 2;
    }
    if (fwrite(odata, sizeof(float), count, of) != count) {
        fprintf(stderr, "short write: %s\n", argv[3]);
        return 2;
    }
    fclose(of);

    CHECK(g_ort->AllocatorFree(alloc, in_name));
    CHECK(g_ort->AllocatorFree(alloc, out_name));
    g_ort->ReleaseTensorTypeAndShapeInfo(info);
    g_ort->ReleaseValue(output);
    g_ort->ReleaseValue(input);
    free(data);
    g_ort->ReleaseMemoryInfo(mem);
    g_ort->ReleaseSession(session);
    g_ort->ReleaseSessionOptions(opts);
    g_ort->ReleaseEnv(env);
    return 0;
}
