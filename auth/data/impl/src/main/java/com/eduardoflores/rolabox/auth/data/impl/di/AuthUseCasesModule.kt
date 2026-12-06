package com.eduardoflores.rolabox.auth.data.impl.di

import android.content.Context
import androidx.credentials.CredentialManager
import com.eduardoflores.rolabox.auth.data.api.DeleteAccountUseCase
import com.eduardoflores.rolabox.auth.data.api.PasswordPolicy
import com.eduardoflores.rolabox.auth.data.api.ResolveStartDestinationUseCase
import com.eduardoflores.rolabox.auth.data.api.SignInUseCase
import com.eduardoflores.rolabox.auth.data.api.SignUpUseCase
import com.eduardoflores.rolabox.auth.data.impl.AndroidAppDataEraser
import com.eduardoflores.rolabox.auth.data.impl.AppDataEraser
import com.eduardoflores.rolabox.auth.data.impl.AuthSyncUserProvider
import com.eduardoflores.rolabox.auth.data.impl.CredentialManagerStateClearer
import com.eduardoflores.rolabox.auth.data.impl.CredentialStateClearer
import com.eduardoflores.rolabox.auth.data.impl.DeleteAccountUseCaseImpl
import com.eduardoflores.rolabox.auth.data.impl.PasswordPolicyImpl
import com.eduardoflores.rolabox.auth.data.impl.ResolveStartDestinationUseCaseImpl
import com.eduardoflores.rolabox.auth.data.impl.SignInUseCaseImpl
import com.eduardoflores.rolabox.auth.data.impl.SignUpUseCaseImpl
import com.eduardoflores.rolabox.common.sync.api.SyncUserProvider
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent

/**
 * Binds auth's rules: the use cases built on the repositories (ADR-021), the password policy, and
 * what auth provides to sync (ADR-020, rule 18). It's apart from [AuthModule], so a test that
 * replaces the repository with a fake still gets the real rules on top of it. Credential Manager's clear is here too,
 * as the delete-account use case calls it, besides the repository.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class AuthUseCasesModule {
    @Binds
    internal abstract fun bindsSignInUseCase(useCase: SignInUseCaseImpl): SignInUseCase

    @Binds
    internal abstract fun bindsSignUpUseCase(useCase: SignUpUseCaseImpl): SignUpUseCase

    @Binds
    internal abstract fun bindsResolveStartDestinationUseCase(
        useCase: ResolveStartDestinationUseCaseImpl,
    ): ResolveStartDestinationUseCase

    @Binds
    internal abstract fun bindsAppDataEraser(eraser: AndroidAppDataEraser): AppDataEraser

    @Binds
    internal abstract fun bindsCredentialStateClearer(clearer: CredentialManagerStateClearer): CredentialStateClearer

    @Binds
    internal abstract fun bindsDeleteAccountUseCase(useCase: DeleteAccountUseCaseImpl): DeleteAccountUseCase

    @Binds
    internal abstract fun bindsPasswordPolicy(policy: PasswordPolicyImpl): PasswordPolicy

    @Binds
    internal abstract fun bindsSyncUserProvider(provider: AuthSyncUserProvider): SyncUserProvider

    companion object {
        // The application context only: clearing needs no Activity (ADR-009, rule 6).
        @Provides
        fun providesCredentialManager(@ApplicationContext context: Context): CredentialManager =
            CredentialManager.create(context)
    }
}
