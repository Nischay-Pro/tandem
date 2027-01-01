package app.tandemforactual.data.planning

/** Written by make-backup-fixtures.py from the documented format: synthetic data only. */
internal object BackupFixtures {
    const val GCM_CIPHERTEXT_HEX = "ba9ffcec0938bec924122c11b7f72c1116a998aac9174a8f24810869543c23c956c8138cb053"

    val PLAIN_ZIP =
        listOf(
            "UEsDBBQAAAAIAAAAgV2EUa8SngEAAABQAAAJAAAAZGIuc3FsaXRl7dkxaxRBFMDxmZ27SyIk60rguCZMc2iIhXspUsYYrkosjAHL",
            "Y0wmsni3t+5OINcIxsYvYZNOsEkZsUuZPnXgQiqtLBRt3LstXEHh2oT/D+bNvFl2eEw3vKdPNiNn9V4/7Rmnl8VtIaV4qLUoVMUf",
            "Xj4qpVyKCc36P0Rl7kL4r/2zuQu/Pel/AAAAAABMakdN1ZtN+WbGmedd61ITZ2bHRf04K68r61vtte223l57tNnW5S/3ol3t7IHT",
            "SRr1TDrQL+3gvja9/n7sdBQ7+8KmiyuVWn2jKUUU79qD7FU3f1F3zL7rj/NO+bhOWM6qG7JWbzRkNi4uMQNrsyJ6fxVU7P27lNj0",
            "7Hh7ccmr1Vcb/6uiOKMTFrPKr2Z6dD+z+fD8c+F/yQMAAAAAALhG5j0VLCWtq/fHl58+Dg9Phm/fDQ+P7kgV3E3CdbN3+kE/Pv3c",
            "7dr0lhi9/78J/2ceAAAAAADATVFTgUxaXlUFM0lY9P+/Cv97HgAAAAAAwPU37alAuVb12YMpqQLPhb8W6P8DAAAAAHAjjfr/ruj/",
            "u/A3UEsDBBQAAAAIAAAAgV2xGlpbRAAAAFMAAAANAAAAbWV0YWRhdGEuanNvbqtWykxRslJQSsusKCktStVNKk1JTy1R0lFQgrD8",
            "EnNTQfLOiWmHVyo4wWVTKwryi0pSUxxLgLKG5mZmpsYmJgYgUAsAUEsDBBQAAAAIAAAAgV2BvBEQEAEAAN0BAAAUAAAAdGFuZGVt",
            "LXBsYW5uaW5nLmpzb251kE1OwzAQRq9ieV1XTdSy6BJW3RTEFrFw7EkUkdjReIyookiIW3CEcAPWuUlPgu3+QKXilTXPM28+97y0",
            "2Eria8ZJGg2t6BppTG0qUUj14js+Y7zwugLa6PiqrN/II4hD7ZduZQuR38lyGtntmSoESaDvTYT5Ir8RWS4WWUQIyqJ2ATz1vE7T",
            "KysbkSDtujTvtM48oqSzehdAz83R+DiNDvAVmN6/f3qswChIEyTGHdZstYhnGGbspNFQ0D+aiK5qHnD6IjaN5HUtzeGNDF0q0ixP",
            "jhgqpA2F5epC6IAoTHcXSrRl3cD8LztblfWGMN75Zpv+0SOGZKmy//jmw/AcqrXpPLnU4cIyqWGZH/P+AFBLAQIUAxQAAAAIAAAA",
            "gV2EUa8SngEAAABQAAAJAAAAAAAAAAAAAACAAQAAAABkYi5zcWxpdGVQSwECFAMUAAAACAAAAIFdsRpaW0QAAABTAAAADQAAAAAA",
            "AAAAAAAAgAHFAQAAbWV0YWRhdGEuanNvblBLAQIUAxQAAAAIAAAAgV2BvBEQEAEAAN0BAAAUAAAAAAAAAAAAAACAATQCAAB0YW5k",
            "ZW0tcGxhbm5pbmcuanNvblBLBQYAAAAAAwADALQAAAB2AwAAAAA=",
        ).joinToString("")

    /** PLAIN_ZIP sealed in three chunks in the second version of the format, made outside the app with Node's crypto. */
    val SEALED_CHUNKED =
        listOf(
            "VE5ETUJLMDIAAzRQICEiIyQlJicoKSorLC0uLwAAAAF7AQIDBAUGBwgJCgsMeEF/kCP3R4BC+pvVosdUl59XXWaDwjSUhWQbgB27",
            "c4iIAemM4Zs+jzPDb/eTRB4nJaAa7cOB9GcCrZGN4E1k0Ipttzp8J7+kzYppbYKmXJprZaIQ8riGTXwASd4UeA3TM+gvp2ToNAuV",
            "itWxKClha/6uPhcUYFT7ivTNiWZIMKO2Px2+9Tn5n3Pg+ubl9gsbXYizvIDVAKqegJC152ZTQ6a1WqLGw5pJ4L6DejBFbcOfljU6",
            "YsNrV4QATk/FKsYI8S0w3oTULFipUSXJlY2vPOJ2whTqjypFAZaReYFrprHSlZo4kAIhPciyoAhnTBVUe6+XlrjueOucKnj0Wyys",
            "jq2/T/4WvsCJPtV9JPk6zry/WJ2lFylBF3fNEa3qSxMZrRXiBhHGgJ7ChhW/FHUDwVyiZ0sO7djCsq9wpO7qbCViKtTYlCg7idOs",
            "YRtBbNy8AADnCk4Nhz0IwLMmpaeO5RuL6TNIYQ2tXN+rDvvP/6FbgfRr5r9rs0lkfgAAAAF7DQ4PEBESExQVFhcYqpmWqgyQ2Zi4",
            "N7TFhxTuG5j2dUmdu92D8/1u3spP+xGy1XKGohYw6kFPjqz0JbxY16pXWugOvsrCw7C3P3u0XcdePVb5Yv1HWR/W48uSglIDsKaQ",
            "4GK850KqGWgCNQo3IpjZ/XoTWTNS//cW7UNyhmRSYbbdBt+R78ukwcr82HvunS3bH+gEAAOUCthFkQ4GxtvOcmG7LQ2GU8tU5qnm",
            "kkvWXNG7HVe681L1jo81QJ6v0NYtNQ5QzSfMJGntteJJPWEMBsRwQYhDN0+sEdQ/xiW1xxHu1JwO9QJU0gBMMMObIdWD9kVGT14G",
            "czkc+i/yD1UWewxKfX2sjVqf+rbBzYykkDMNNRVzh8ogH9xd3ang5nb8skOWyre+GBvjDrUyxOCFVrKO/a2qMDQ8bUP4qQCPCJB9",
            "HF+DJGZJMhk+05UGjYaUR9fHjcFvHZmMallbOh1tMidbhplbzg1TC9l5UxFigv6RjLAg1GItE3XnD6hIKLsiwI79mpqzkwEAAAF6",
            "GRobHB0eHyAhIiMk4/0+JMnTNlGyTMA9D6k8sW648l8LlS/N3yaD/dEXG4aHf71erWd/YOR6c8eQ1JExC1RsdrmceI2idM43LEtq",
            "2Xr351jOmCWhLE0saGYImG/X3ebWcOO9fqLakHZ5Q83qkeJmhUPo+4BiyLbdGo7g59hf1mhRiF7Ai4b+Uw4Hw7kLrYhGGPlXuW6n",
            "8/6EXeNn8lQvR1hHZr/aBLpDNsbCZswIuHHoLi5og1HUWukbjxutyny6INlP5gBitw3wKkHRvEqeGX7E2nAzTghe03e0xU0NDU23",
            "7h2i14mOkSCxRGonn7JvoT1bUL7hiD7MTmqXjrwANAK+kcD1ElYFWwo3oMgRxlQ59vh0v4CPvn6BvsVb0wkABy+E+7PFXO+UOF0S",
            "pV2UtOTDiY9BLioA2bm1kECDZjq+aCsOhgE5F7N7VJv29On/mZ6M07MheDRmO94BKqhPn+fPqo42Xh3ALzdTzilQjUTQdBuXyO4T",
            "xeVT/jbVnwoTLTg2FtMU",
        ).joinToString("")

    val SEALED =
        listOf(
            "VE5ETUJLMDEAAzRQAAECAwQFBgcICQoLDA0OD2RlZmdoaWprbG1ub5mtkZx1XcqgTzJcfVfDxjTcw3KLCr4yj4sT3JF/3Gs/F6sB",
            "yHWBB46gir1yWGzteW6hT44hoBYVto3JrFGJwNfsq7qV5Xk+WD8K8prkDDLYw184TQ3C0752k230sdnc8mr/lBRgHWHTD3e6Fzf2",
            "CHwAuhbavqQpziqnCJaIgnG0RlKlxiVGrFsc2FKGTZDg5l9SzXevAfOSgkMgYNTnL93LcW6/MO/31MNBJ1J+CreKGzk0m0blkJIU",
            "o5uOD17e7EHqKfDX8jEjYy6UDhNBAbmaHUGUN4SXwPYE/O35+avXj04mjc1KGw1oK89L/qRMeHoH7D9UoUZxJ5MEY0WHWfjc8i1O",
            "gZf73t/DVmcwK0fHcVze5Ji796kOl4i90omVbjAYemOghQZ3GISnaQBfoHB0NVM68snXPXvDSjcT3jGWvHYBIa43PWF5OZKPYUlm",
            "DWVLNMRTnPlCbJzqFdL6V176GHBD06lZHibfdkRrY/qtuf1QcuGCX1GvBFujDh0FQVNcdtL1HkM+nGJqW5LJ7oOHvypDX3o+ZUjX",
            "nJKEvBQmO1gJudGGNIxrBDSRZlEjdceGHEJLxs+yjHaajrTD5O+0kceVbxLlLVBpXHL5uUWdyIVuTXUlcdwcWiFrVYaWQ72FJQWF",
            "r0Zb6WqI4tD3Mv+VZ6/M+HSaQGScUsKBF9VbXOoAkSeDQ5KKMIEm1WhxDRjZNETRGwrGAxgVn6rVW6toB0cwBos2ksKEHOU2DqVa",
            "ctB9iiD1BJzYr6bVyYgjjIInOPI5GVcKdYEBfbZYwKoM7w3iAclSU2wM0CCmqt/Nr3EagZQOjFu5ZuWtB55B31i9RLEgNEHPdvE4",
            "OrCF1npemXJHHnvk4HeRb143GtZ8F+njuJhWOp/RBQGuBIio2YSrVH6h2wMNRkfhcUUVbzh2nhl8wnKt0776jPkCARiSEgoPp9pA",
            "VF2l5rx+27A92JkOt+NzcQfG1qgfBhhqTvbPv/9nfp34NG29bC8keKq5bGwslGDDYtjW5hnSiwd73RRc4yv689YKypbIDn8DJB34",
            "JWsfWVY4q4kpIg3FLdrCbf3Nc0tIeEJgDD/s0ADj0sykzO+BTiDSncX7MGVBssNOen13IhqGVLgpMjRHvwsPBObAl5SrnZHSPpGf",
            "pKbpILNn71jK6f0XmWWp4Rfl+ahlzOj1OKMUQmX6eMAhA4HsrXE2PpB2ICSx2sA/5YNTLJVuRJnHIMn1WPAXMXvPRMQaOdqlWjgv",
            "iKOcHk84h7twfq+TczGGttLXiuwE4UmgKNp29lI/BTOLtG/BsZay+SrxsKFvR3FYwFN18dMeCa1xdLhIJjP4WzztWlNIWwGo7FvY",
            "wv3syxLp3Pg8uHtjW32OqRspo9GsEsgtwmMei+a3D/pxGf2POgy8Zh24Av3TnzoCvRQHxXwuMjyuE6lZN5Sn7DgwrHYDQqjSJxs7",
            "OoI0WST3qxaBhnaqAq5op5R7fw==",
        ).joinToString("")

    val SEALED_E2E =
        listOf(
            "VE5ETUJLMDEAAzRQAAECAwQFBgcICQoLDA0OD2RlZmdoaWprbG1ub5mtkZx1XcqgTzJcfVfDxjTcw3KLCr4yj4sT3JF/3Gs/F6sB",
            "yHWBB46gir1yWGzteW6hT44hoBYVto3JrFGJwNfsq7qV5Xk+WD8K8prkDDLYw184TQ3C0752k230sdnc8mr/lBRgHWHTD3e6Fzf2",
            "CHwAuhbavqQpziqnCJaIgnG0RlKlxiVGrFsc2FKGTZDg5l9SzXevAfOSgkMgYNTnL93LcW6/MO/31MNBJ1J+CreKGzk0m0blkJIU",
            "o5uOD17e7EHqKfDX8jEjYy6UDhNBAbmaHUGUN4SXwPYE/O35+avXj04mjc1KGw1oK89L/qRMeHoH7D9UoUZxJ5MEY0WHWfjc8i1O",
            "gZf73t/DVmcwK0fHcVze5Ji796kOl4i90omVbjAYemOghQZ3GISnaQBfoHB0NVM68snXPXvDSjcT3jGWvHYBIa43PWF5OZKPYUlm",
            "DWVLNMRTnPlCbJzqFdL6V176GHBD06lZHibfdkRrY/qtuf1QcuGCX1GvBFujDh0FQVNcdtL1HkM+nGJqW5LJ7oOHvypDX3o+ZUjX",
            "nJKEvBQmO1gJudGGNIxrBDSRZlEjdceGHEJLxs+yjHaajrTD5O+0kceVbxLlLVBpXHL5uUWdyIVuS42huPYcWiGhVYaWQ72FJQWF",
            "r0Zb6WqI4tD3Mv+VZ6/M+HSaQGScUsKBF9VbXPUHjbr/QgrxLUrZBItJkhQus3deuUq5LU3UaqnjMpvTnLoZR0XkfbQgrsly1KH8",
            "3uN/2tEfvgFVBhdcSIkrDCdbQ/J7InpaWUiS0WJdjqFYficXMPe3FEhq7uvNxOboy1tk8vtg8cv0KKfAtfItFD/hE/wch6ndNCws",
            "/tJVyPJy4M7vo2IGJry3gCst7ckRtMAVudmL1FgrImbHnPIT1QdTgk65KUOpf7GnyDw315GXPOp8vyf2DdzMJFthFms+MEEQGQaZ",
            "HoJ3fwSoPVADlihmyL5O+d1SI89Ka+hNnUvDPEztQCuYOgb0lye+Faq5aTUu8bcaxTuq2HRZtL/CvAt9yTY/lSt3QhEMpIINaA8o",
            "01xxUQ9yTxRXTVR2aSUUU1es7ZK42Q4UvkDJCwu5ZHtRjVYyeBpHC4JM3bRHTynoV4toJ7CRV3aQRRSKSBK7o0Q5AhKiDL+g3837",
            "Xaju4jC6PzXzHxU4HdZkZjz08wgKSj2jsyad9SAgblLu3R/EFL+8LLeUfbS0ojU2GLwM0ldVF91QDJ3DF+9rKRWScfWXnOzpirSZ",
            "y+K7AUIi16A6fbmEZCWGttrfiuyFPaU+Iy4gaFM/VjPbtGLIsZay+SrxsKFvR/HZBFJ18b4fH+JmZKBAfDzbf1O/BVFeTwK85FvY",
            "ynyxfHFqzyotqGv7W31TpRspt9GsEsgtwmMeC+dyjvtFdpj7Lwmzdhn7Rf7QkAQn1Xh06AJdXVL2WKxftskFxviZsXe3QkDTURgv",
            "OoI0zhGxcMHAoD+oj8/+kFKnyTZjrZfsV1JsIg0gy1U9aWCmadoSSQ7yfC+e6pwlcn5tsaNjIwaPtATIohsTAtfvJk4ToAQOtI1j",
        ).joinToString("")
}
