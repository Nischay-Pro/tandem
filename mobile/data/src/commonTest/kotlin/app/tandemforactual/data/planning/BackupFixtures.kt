package app.tandemforactual.data.planning

/** Written by make-backup-fixtures.py from the documented format: synthetic data, a made-up passphrase. */
internal object BackupFixtures {
    const val PASSPHRASE = "Pässwörd-é-東京 (synthetic)"
    const val GCM_CIPHERTEXT_HEX = "ba9ffcec0938bec924122c11b7f72c1116a998aac9174a8f24810869543c23c956c8138cb053"

    val PLAIN_ZIP =
        listOf(
            "UEsDBBQAAAAIAAAAgV1JD5/dpgEAAABQAAAJAAAAZGIuc3FsaXRl7dkxaxRBFMDxmZ29SyIk64pwXBOmOWKIiHspUmoMVyUWMQHL",
            "Y5JMZPFub7M7gVwKwdj4JWzsBBtLxS6lvXXgxMpUFoo27t0qnqCoZcL/B/Nm5i07PKYb3sb6Wuys3u1lXeP0orgopBQ3tRZC+MWo",
            "iJ+877kfpPg7X1w73JsOPgt/5kQED4I3MydB6x/+AwAAAADgv2yriVqjIR9OObPVsS4zSW62XdxL8vG1v3KntbzZ0pvLt9ZaevzL",
            "lXhHO3vgdJrFXZP19X3bv6pNt7efOB0nzt6z2fySX62tNqSIkx17kO91ihd12+y73mjfHj+uHY3vKquyWqvXZT4qLjV9a/Myer8U",
            "VOZ+X0piunaUnl/wqrUb9T9VUZ7RjspZFVczObyf6WJ4wVsRfCgCAAAAAAA4Qy57KlxIm++fvHj36vng6OXg0ePB0dNLUoVzabRi",
            "do+f6dvHrzsdm10Qw/f/RxF8KQIAAAAAADgvqiqUadOrqHAqjcr+/6kIPhUBAAAAAACcfZOeCpVrVu5en5Aq9Fz0dZb+PwAAAAAA",
            "59Kw/+/K/r+LvgFQSwMEFAAAAAgAAACBXbEaWltEAAAAUwAAAA0AAABtZXRhZGF0YS5qc29uq1bKTFGyUlBKy6woKS1K1U0qTUlP",
            "LVHSUVCCsPwSc1NB8s6JaYdXKjjBZVMrCvKLSlJTHEuAsobmZmamxiYmBiBQCwBQSwMEFAAAAAgAAACBXYG8ERAQAQAA3QEAABQA",
            "AAB0YW5kZW0tcGxhbm5pbmcuanNvbnWQTU7DMBBGr2J5XVdN1LLoElbdFMQWsXDsSRSR2NF4jKiiSIhbcIRwA9a5SU+C7f5ApeKV",
            "Nc8zbz73vLTYSuJrxkkaDa3oGmlMbSpRSPXiOz5jvPC6Atro+Kqs38gjiEPtl25lC5HfyXIa2e2ZKgRJoO9NhPkivxFZLhZZRAjK",
            "onYBPPW8TtMrKxuRIO26NO+0zjyipLN6F0DPzdH4OI0O8BWY3r9/eqzAKEgTJMYd1my1iGcYZuyk0VDQP5qIrmoecPoiNo3kdS3N",
            "4Y0MXSrSLE+OGCqkDYXl6kLogChMdxdKtGXdwPwvO1uV9YYw3vlmm/7RI4ZkqbL/+ObD8Byqtek8udThwjKpYZkf8/4AUEsBAhQD",
            "FAAAAAgAAACBXUkPn92mAQAAAFAAAAkAAAAAAAAAAAAAAIABAAAAAGRiLnNxbGl0ZVBLAQIUAxQAAAAIAAAAgV2xGlpbRAAAAFMA",
            "AAANAAAAAAAAAAAAAACAAc0BAABtZXRhZGF0YS5qc29uUEsBAhQDFAAAAAgAAACBXYG8ERAQAQAA3QEAABQAAAAAAAAAAAAAAIAB",
            "PAIAAHRhbmRlbS1wbGFubmluZy5qc29uUEsFBgAAAAADAAMAtAAAAH4DAAAAAA==",
        ).joinToString("")

    val SEALED =
        listOf(
            "VE5ETUJLMDEAAzRQAAECAwQFBgcICQoLDA0OD2RlZmdoaWprbG1ub5mtkZx1XcqgTzJcfVfDC2rsDEqLCr4yj4sT3JF/3Gs/F6sB",
            "yHWBB46gir1yWGzteW6hSY4hoBbVJmn8RhuDwNrsq7o58YBRYoIK8po6ZuRRGodlOKxJ0bloRCkLE22OoB6aqJdgHecz9k0kTAWQ",
            "D77h86mcvqw8ZXDTRdJirhPV8z5qDQ719uvmi2f7CBVRqULxp9uvtiUzFAnF9XnS7r3TL1xmxn4BGJwOnGAVQoStWtIrKS+i3UeP",
            "Dt2EYk5jEoundK4C4MXwaExVk6XGp/6GHiC464Xyz8GwwPhyTj2ql5JEP7oLK1YfDizutq9PT7G5mnMhmPVHlQenc7U+30ir3Pe/",
            "Pnu30oOSyGLUEGWThNp4kZ02D9u3HJQ4TuI90uYEKjKArIF5kWrAibjBpV73/Dwbfagjb+nVQtSfQc9uF4z0y0KQ8isk2bLuGYg9",
            "HBnbcCJuidVn+XQzqW85IcsayEpU+06vcSByg0nFYF7NhVWUPrbL4cr6byRgdE2BVTdmeBEC4QQvIAY5CBOFtN3qlbMgk+cScepY",
            "zQFOQuuPM6bpjzwvdDU9bZCB0fK00RTXVDUk7zvueAN8UwY5G0Fcbpu36L1B5KrC18z44Q6ezBAz/G93Kpgc23yJT9zNCr2FJTvg",
            "2ycyiB7pod/wPPVfRQSuw7WnfoUBNKb5iM3eWwvh8EGDWJWWSk7fZldTjAh7eH1Eji6/eiu+RehY/goalHF/ZgF2n26wKV+7qDHa",
            "tOYQLLaYIZ7s/63VkcMgiBd6uU4gCUcL9NxdwKdIxKsM76SCb60jPkF8yCCmoNPO5S8ck5UOkKWTBkzueLabLWyu0MzkwAa/WXF7",
            "s3KGToRBUPdb2bIYpJzNdt2W5irXYxgirGo/tNyiXt3USVY5p9b1dZMkCgf1+OFYBOftbbJSrkWZ34r/obBsLQv1OctU2xog1fsS",
            "/0iYJAa9aee3RxS5P3HIqocUIzx2ZhDRFg8O5CLaVOhLG0KXwNdiYSPkdsH5xZQkpkcDS5ubgkmDKRWtkHdxBM+6EMPHSTj0hi3F",
            "9aaE4DFCBxTpVjFl3Kh/iKWV8aUKto1AJiJA1Ur84XG/Y9VRgIfTH6puFpxm5Qrrto3drlt0phjfv2mvD1MjFcdQzGSJS8wSVbU6",
            "Ehy59Ndh2Li8kf4Qj6H29gY7YbTtaU7SJ2F2oAVhczDLA9GnpHMiPQUrpHUWyF4+ZN4acwqz65jHIMmlWPAeMXvPxMUaOdqlPlqB",
            "+tLwdzs5td4CDdf5E1TW/dvVnu+RvPi6eoEy9tNi5ynR7ybBsZbh+SrxvaFvR/FZBVJ18b57/c3YFMwpZTz/VTbcZTNkJXHTgguT",
            "y//4yIe0XUQlqGti2iDSFAo5p9CsEhUswmMKi+a3j/tFG/2PTm1SA0TXL43LnzoIsRdNm3o8MzyXNstxXefIgmt7qnC3QqjSUhg4",
            "OjY0zhHPc8HAoD+K5R8yCxTinuT/GoXv0D8Z",
        ).joinToString("")

    val SEALED_E2E =
        listOf(
            "VE5ETUJLMDEAAzRQAAECAwQFBgcICQoLDA0OD2RlZmdoaWprbG1ub5mtkZx1XcqgTzJcfVfDC2rsDEqLCr4yj4sT3JF/3Gs/F6sB",
            "yHWBB46gir1yWGzteW6hSY4hoBbVJmn8RhuDwNrsq7o58YBRYoIK8po6ZuRRGodlOKxJ0bloRCkLE22OoB6aqJdgHecz9k0kTAWQ",
            "D77h86mcvqw8ZXDTRdJirhPV8z5qDQ719uvmi2f7CBVRqULxp9uvtiUzFAnF9XnS7r3TL1xmxn4BGJwOnGAVQoStWtIrKS+i3UeP",
            "Dt2EYk5jEoundK4C4MXwaExVk6XGp/6GHiC464Xyz8GwwPhyTj2ql5JEP7oLK1YfDizutq9PT7G5mnMhmPVHlQenc7U+30ir3Pe/",
            "Pnu30oOSyGLUEGWThNp4kZ02D9u3HJQ4TuI90uYEKjKArIF5kWrAibjBpV73/Dwbfagjb+nVQtSfQc9uF4z0y0KQ8isk2bLuGYg9",
            "HBnbcCJuidVn+XQzqW85IcsayEpU+06vcSByg0nFYF7NhVWUPrbL4cr6byRgdE2BVTdmeBEC4QQvIAY5CBOFtN3qlbMgk+cScepY",
            "zQFOQuuPM6bpjzwvdDU9bZCB0fK00RTXVDUk7zvueAN8UwY5G0Fcbpu36L1B5KrC18z44Q6ezBAz/G93Kpgc23yPt1gEIL2FJfHg",
            "2ycyiB7pod/wPPVfRQSuw7WnfoUBNKb5iM3eWwvh8EGDWJWWVUnD+ytSFHNms4KVbRYgdtw5dmf6vnU0wbCKZTcfr9Ur1Hb6ZuM1",
            "wkKiAPJCJThAzK+FYCmaFZrTCMehCE+LUaAmwOVz6fsgJjcuu6htNRXt4tWXnjaJwUkiWP5gqYD3LDKdF9jmvSHgkqFWrGp0Pi0s",
            "/k41ppYDjeOfu2IGLLC0ynUr/8gRqD7N2XDIq7EBdyvVCIvXYCzSEvq8cLz5exmONP8fLRZrWAMgpqhHCFHO3guIbJCKuSyId5gF",
            "jOS6bxkDtT79mMYgh6cuSrlaklQJOy1ZzJv7g3e3pM+Ypk4Uc11c10PqHYgCzQ5JpkcGEpn+VZAkymmT/fxOvHbbD+LtVP2Se1BN",
            "cmIuHT8OFcQfYV9theKbFdv6qBZOSVt+jEPeDLpdrQUNHPCKi91lqF8vry9Q35998Towf12JTL7ySXaqpUQg234n7Kl+Uni190yv",
            "lBUo2qWAhNxFn/nSDHwmmz/NiZtp2oNVDHB8AGrnpmZAhlgQ4ak0r8r1Ol2vBtQsQzyKvT8EJpE6H5ZbmstNdezjkPNVJqa9UAe0",
            "y19VQXfpOWhBTPDmHk6G5pHWiPiGqPi6coky9lK+C3qEK79nsJay+XrxsKhvR/FZBVJ18b57fUwUFcwpCD3pGiHMfTs+KlL37VnM",
            "yensy5O8XUQtKTbVuaPBxhspt0isEsggwmMei+a3j/tFG/0PT6DTAni4SvnemjUYtVQKmHkzDRn/WrhcI5Sn7DMwr3Y2Hwr4krEl",
            "O4I0JhCxcNXAoD8ojpH8kFLTqNgGrvjBJ0psIgcsyB9jb3KnaeM3KyaYD0DwudcjdMptsaPOIAWPAAQfBxo41rBzn3BVxj+23zi3",
            "QobU5YgTQ/8=",
        ).joinToString("")
}
